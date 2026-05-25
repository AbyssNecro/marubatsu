package com.example.marubatsu;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 〇× ゲームの盤面と進行状態を保持するモデルクラス。
 * <p>
 * 3×3 のセル配列、現在の手番、勝敗判定ロジックを内包し、UI からは独立して
 * 動作する。スレッドセーフではないため、JavaFX アプリケーションスレッド
 * からのみアクセスすること。
 * </p>
 * <p>
 * モードは {@link Mode#CLASSIC}（通常の三目並べ）と {@link Mode#SLIDING}
 * （4 個目を置くと同色の 1 個目が消えるバリエーション）の 2 種類。
 * </p>
 */
public class Game {

    /**
     * セルに置かれた駒の種類。
     * <ul>
     *   <li>{@link #EMPTY} … 空きマス</li>
     *   <li>{@link #MARU}  … 〇（プレイヤー、先手）</li>
     *   <li>{@link #BATSU} … ×（CPU、後手）</li>
     * </ul>
     */
    public enum Mark { EMPTY, MARU, BATSU }

    /**
     * ゲームの進行結果。
     * <ul>
     *   <li>{@link #ONGOING}   … 対局継続中</li>
     *   <li>{@link #MARU_WIN}  … 〇 の勝ち</li>
     *   <li>{@link #BATSU_WIN} … × の勝ち</li>
     *   <li>{@link #DRAW}      … 引き分け</li>
     * </ul>
     */
    public enum Result { ONGOING, MARU_WIN, BATSU_WIN, DRAW }

    /**
     * ゲームの遊び方モード。
     * <ul>
     *   <li>{@link #CLASSIC} … 通常の三目並べ。マスが埋まったら引き分け</li>
     *   <li>{@link #SLIDING} … 各プレイヤー盤上に最大 3 個まで。
     *       4 個目を置くと同色の最古マークが消える。盤面は常に空きが残るため
     *       引き分けは発生しない</li>
     * </ul>
     */
    public enum Mode { CLASSIC, SLIDING }

    /**
     * 勝利となる 8 ラインのインデックス組み合わせ。
     * 横 3 行、縦 3 列、斜め 2 本の順に並んでいる。
     * <p>
     * パッケージプライベートにしてあるのは、{@link Cpu} の評価関数から
     * 共有して参照するため。
     * </p>
     */
    static final int[][] LINES = {
        {0,1,2},{3,4,5},{6,7,8},
        {0,3,6},{1,4,7},{2,5,8},
        {0,4,8},{2,4,6}
    };

    /** SLIDING モードで盤上に許可される 1 プレイヤーあたりのマーク数。 */
    private static final int SLIDING_MAX_MARKS = 3;

    /** 盤面の 9 セル。インデックスは左上から右下へ 0〜8。 */
    private final Mark[] cells = new Mark[9];

    /** 〇 の着手順序（古い順）。SLIDING モードでスライド対象を決めるのに使う。 */
    private final Deque<Integer> maruHistory = new ArrayDeque<>();

    /** × の着手順序（古い順）。SLIDING モードでスライド対象を決めるのに使う。 */
    private final Deque<Integer> batsuHistory = new ArrayDeque<>();

    /** 現在の手番。{@link Mark#MARU} または {@link Mark#BATSU}。 */
    private Mark turn;

    /** 現在のゲームモード。初期値は {@link Mode#CLASSIC}。 */
    private Mode mode = Mode.CLASSIC;

    /**
     * 新しいゲームを生成する。盤面は空、先手は {@link Mark#MARU}、
     * モードは {@link Mode#CLASSIC}。
     */
    public Game() {
        reset();
    }

    /**
     * 盤面を初期状態に戻す。全セルを {@link Mark#EMPTY} にし、
     * 着手履歴をクリアし、手番を {@link Mark#MARU}（先手）に設定する。
     * モード設定は変更しない。
     * <p>
     * コンストラクタから呼ばれるため {@code final}。サブクラスでの
     * オーバーライドを防いでいる。
     * </p>
     */
    public final void reset() {
        for (int i = 0; i < 9; i++) cells[i] = Mark.EMPTY;
        maruHistory.clear();
        batsuHistory.clear();
        turn = Mark.MARU;
    }

    /**
     * 現在のゲームモードを返す。
     *
     * @return 現在のモード
     */
    public Mode mode() {
        return mode;
    }

    /**
     * ゲームモードを変更する。変更後はゲーム状態がリセットされる。
     *
     * @param mode 新しいモード
     */
    public void setMode(Mode mode) {
        this.mode = mode;
        reset();
    }

    /**
     * 指定インデックスのセルに置かれているマークを返す。
     *
     * @param index セル位置（0〜8、左上から右下へ）
     * @return そのセルのマーク。空マスは {@link Mark#EMPTY}
     * @throws ArrayIndexOutOfBoundsException インデックスが範囲外の場合
     */
    public Mark cell(int index) {
        return cells[index];
    }

    /**
     * 現在の手番を返す。
     *
     * @return 次に着手するプレイヤーのマーク
     */
    public Mark turn() {
        return turn;
    }

    /**
     * 指定セルに現在の手番のマークを置く。
     * <p>
     * 置けた場合は手番を反転して {@code true} を返す。{@link Mode#SLIDING} で
     * 同色のマークが既に {@value #SLIDING_MAX_MARKS} 個盤上にある状態で
     * さらに 1 個置くと、同色の最古マークが消える（スライド）。
     * </p>
     * <p>
     * 次のいずれかに該当する場合は何もせず {@code false} を返す。
     * </p>
     * <ul>
     *   <li>インデックスが 0〜8 の範囲外</li>
     *   <li>そのセルが既に埋まっている</li>
     *   <li>すでに勝敗 or 引き分けが確定している</li>
     * </ul>
     *
     * @param index 着手位置（0〜8）
     * @return 着手に成功すれば {@code true}、無効な手なら {@code false}
     */
    public boolean place(int index) {
        if (index < 0 || index >= 9) return false;
        if (cells[index] != Mark.EMPTY) return false;
        if (result() != Result.ONGOING) return false;

        cells[index] = turn;
        Deque<Integer> history = (turn == Mark.MARU) ? maruHistory : batsuHistory;
        history.addLast(index);

        if (mode == Mode.SLIDING && history.size() > SLIDING_MAX_MARKS) {
            int oldest = history.removeFirst();
            cells[oldest] = Mark.EMPTY;
        }

        turn = (turn == Mark.MARU) ? Mark.BATSU : Mark.MARU;
        return true;
    }

    /**
     * 現在の盤面の結果を判定する。
     * <p>
     * いずれかのラインが揃っていれば勝者を、揃っておらず空マスがあれば
     * {@link Result#ONGOING}、すべて埋まっていて勝者がいなければ
     * {@link Result#DRAW} を返す。{@link Mode#SLIDING} では盤面が満杯に
     * なることがないため {@link Result#DRAW} は実質的に発生しない。
     * </p>
     *
     * @return 現在のゲーム結果
     */
    public Result result() {
        for (int[] line : LINES) {
            Mark a = cells[line[0]];
            if (a == Mark.EMPTY) continue;
            if (a == cells[line[1]] && a == cells[line[2]]) {
                return (a == Mark.MARU) ? Result.MARU_WIN : Result.BATSU_WIN;
            }
        }
        for (Mark m : cells) {
            if (m == Mark.EMPTY) return Result.ONGOING;
        }
        return Result.DRAW;
    }

    /**
     * 揃っている勝利ラインを返す。UI で勝ち筋をハイライトする用途に使う。
     *
     * @return 揃っているラインの 3 つのインデックス配列。
     *         勝敗未定の場合は {@code null}
     */
    public int[] winningLine() {
        for (int[] line : LINES) {
            Mark a = cells[line[0]];
            if (a == Mark.EMPTY) continue;
            if (a == cells[line[1]] && a == cells[line[2]]) return line;
        }
        return null;
    }

    /**
     * 空きマスのインデックス一覧を返す。CPU の合法手列挙に用いる。
     *
     * @return 空きマスのインデックス（0〜8）のリスト。
     *         盤面が満杯なら空のリスト
     */
    public List<Integer> emptyIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (cells[i] == Mark.EMPTY) out.add(i);
        }
        return out;
    }

    /**
     * 次の同色着手でスライドにより消えるセルのインデックスを返す。
     * {@link Mode#SLIDING} 専用。
     *
     * @param mark 対象のマーク種別
     * @return 次に消えるセルのインデックス（0〜8）。
     *         スライド対象が無い場合（モードが CLASSIC、または当該プレイヤーの
     *         マークが {@value #SLIDING_MAX_MARKS} 個未満）は {@code -1}
     */
    public int nextToVanish(Mark mark) {
        if (mode != Mode.SLIDING) return -1;
        Deque<Integer> history = (mark == Mark.MARU) ? maruHistory : batsuHistory;
        if (history.size() < SLIDING_MAX_MARKS) return -1;
        return history.peekFirst();
    }

    /**
     * 現在の盤面・着手履歴・手番・モードを保持した独立したコピーを返す。
     * CPU が先読み（ミニマックス）で仮想着手するときに使う。
     *
     * @return 同じ状態を持つ新しい {@link Game} インスタンス
     */
    public Game copy() {
        Game g = new Game();
        System.arraycopy(this.cells, 0, g.cells, 0, 9);
        g.turn = this.turn;
        g.mode = this.mode;
        g.maruHistory.addAll(this.maruHistory);
        g.batsuHistory.addAll(this.batsuHistory);
        return g;
    }
}
