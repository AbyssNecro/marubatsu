package com.example.marubatsu;

import java.util.List;
import java.util.Random;

/**
 * CPU プレイヤーの思考ルーチン。
 * <p>
 * 難易度 {@link Difficulty#EASY} では空きマスからランダムに 1 つ選び、
 * {@link Difficulty#HARD} ではミニマックス法で最善手を選ぶ。〇× は
 * 探索空間が極めて小さい（約 5,478 局面）ため、α-β 枝刈り無しの
 * 全探索でも実用上一瞬で終わる。
 * </p>
 */
public class Cpu {

    /**
     * CPU の難易度。
     * <ul>
     *   <li>{@link #EASY} … ランダム着手</li>
     *   <li>{@link #HARD} … ミニマックス法による最善手（理論上負けない）</li>
     * </ul>
     */
    public enum Difficulty { EASY, HARD }

    /** EASY モードで使用する乱数生成器。 */
    private final Random random = new Random();

    /**
     * 指定された盤面に対する CPU の着手位置を決定する。
     * <p>
     * 盤面は変更しない（読み取りのみ）。実際の着手は呼び出し側で
     * {@link Game#place(int)} を行うこと。
     * </p>
     *
     * @param game       現在のゲーム状態（手番は CPU の側になっている前提）
     * @param difficulty CPU の難易度
     * @return 着手すべきセルインデックス（0〜8）。
     *         空きマスが無い場合は {@code -1}
     */
    public int chooseMove(Game game, Difficulty difficulty) {
        List<Integer> empties = game.emptyIndices();
        if (empties.isEmpty()) return -1;
        if (difficulty == Difficulty.EASY) {
            return empties.get(random.nextInt(empties.size()));
        }
        return bestMove(game);
    }

    /**
     * ミニマックス法で全合法手を評価し、最大スコアの手を選ぶ。
     * 同点の手が複数ある場合は最初に見つかったものを返す。
     *
     * @param game 現在のゲーム状態（手番が CPU の側）
     * @return 最善と判定されたセルインデックス
     */
    private int bestMove(Game game) {
        Game.Mark me = game.turn();
        int bestScore = Integer.MIN_VALUE;
        int bestIndex = -1;
        for (int i : game.emptyIndices()) {
            Game next = game.copy();
            next.place(i);
            int score = minimax(next, me, false);
            if (score > bestScore) {
                bestScore = score;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    /**
     * ミニマックス再帰本体。終局までの全探索を行い、自分視点のスコアを返す。
     * <p>
     * 自分の手番（maximizing）では子ノードの最大値を、
     * 相手の手番（minimizing）では最小値を取る。
     * </p>
     *
     * @param game       評価対象の盤面（呼び出し側がコピー済みであること）
     * @param me         スコアを計算する基準となるプレイヤー
     * @param maximizing 現在の手番が {@code me} 側なら {@code true}
     * @return 終局まで読み切ったときの {@code me} 視点スコア
     *         （+1=勝ち、0=引き分け、-1=負け）
     */
    private int minimax(Game game, Game.Mark me, boolean maximizing) {
        Game.Result r = game.result();
        if (r != Game.Result.ONGOING) {
            return terminalScore(r, me);
        }
        if (maximizing) {
            int best = Integer.MIN_VALUE;
            for (int i : game.emptyIndices()) {
                Game next = game.copy();
                next.place(i);
                best = Math.max(best, minimax(next, me, false));
            }
            return best;
        } else {
            int best = Integer.MAX_VALUE;
            for (int i : game.emptyIndices()) {
                Game next = game.copy();
                next.place(i);
                best = Math.min(best, minimax(next, me, true));
            }
            return best;
        }
    }

    /**
     * 終局状態を {@code me} 視点のスコアに変換する。
     *
     * @param r  終局時のゲーム結果（{@link Game.Result#ONGOING} を渡してはいけない）
     * @param me スコア基準となるプレイヤー
     * @return {@code me} の勝ち=+1、負け=-1、引き分け=0
     */
    private int terminalScore(Game.Result r, Game.Mark me) {
        if (r == Game.Result.DRAW) return 0;
        boolean meWon =
            (me == Game.Mark.MARU && r == Game.Result.MARU_WIN) ||
            (me == Game.Mark.BATSU && r == Game.Result.BATSU_WIN);
        return meWon ? 1 : -1;
    }
}
