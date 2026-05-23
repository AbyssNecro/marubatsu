package com.example.marubatsu;

import java.util.ArrayList;
import java.util.List;

/**
 * 〇× ゲームの盤面と進行状態を保持するモデルクラス。
 * <p>
 * 3×3 のセル配列、現在の手番、勝敗判定ロジックを内包し、UI からは独立して
 * 動作する。スレッドセーフではないため、JavaFX アプリケーションスレッド
 * からのみアクセスすること。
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
     * 勝利となる 8 ラインのインデックス組み合わせ。
     * 横 3 行、縦 3 列、斜め 2 本の順に並んでいる。
     */
    private static final int[][] LINES = {
        {0,1,2},{3,4,5},{6,7,8},
        {0,3,6},{1,4,7},{2,5,8},
        {0,4,8},{2,4,6}
    };

    /** 盤面の 9 セル。インデックスは左上から右下へ 0〜8。 */
    private final Mark[] cells = new Mark[9];

    /** 現在の手番。{@link Mark#MARU} または {@link Mark#BATSU}。 */
    private Mark turn;

    /**
     * 新しいゲームを生成する。盤面は空、先手は {@link Mark#MARU}。
     */
    public Game() {
        reset();
    }

    /**
     * 盤面を初期状態に戻す。全セルを {@link Mark#EMPTY} にし、
     * 手番を {@link Mark#MARU}（先手）に設定する。
     * <p>
     * コンストラクタから呼ばれるため {@code final}。サブクラスでの
     * オーバーライドを防いでいる。
     * </p>
     */
    public final void reset() {
        for (int i = 0; i < 9; i++) cells[i] = Mark.EMPTY;
        turn = Mark.MARU;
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
     * 置けた場合は手番を反転して {@code true} を返す。次のいずれかに
     * 該当する場合は何もせず {@code false} を返す。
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
        turn = (turn == Mark.MARU) ? Mark.BATSU : Mark.MARU;
        return true;
    }

    /**
     * 現在の盤面の結果を判定する。
     * <p>
     * いずれかのラインが揃っていれば勝者を、揃っておらず空マスがあれば
     * {@link Result#ONGOING}、すべて埋まっていて勝者がいなければ
     * {@link Result#DRAW} を返す。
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
     * 現在の盤面と手番を保持した独立したコピーを返す。
     * CPU が先読み（ミニマックス）で仮想着手するときに使う。
     *
     * @return 同じ状態を持つ新しい {@link Game} インスタンス
     */
    public Game copy() {
        Game g = new Game();
        System.arraycopy(this.cells, 0, g.cells, 0, 9);
        g.turn = this.turn;
        return g;
    }
}
