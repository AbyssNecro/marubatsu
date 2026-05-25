package com.example.marubatsu;

import java.util.List;
import java.util.Random;

/**
 * CPU プレイヤーの思考ルーチン。
 * <p>
 * 難易度 {@link Difficulty#EASY} では空きマスからランダムに 1 つ選び、
 * {@link Difficulty#HARD} ではミニマックス法で最善手を選ぶ。
 * </p>
 * <ul>
 *   <li>{@link Game.Mode#CLASSIC} … 終局までの完全読み（〇× は約 5,478 局面で一瞬）</li>
 *   <li>{@link Game.Mode#SLIDING} … 探索木が無限になり得るため、
 *       深さ {@value #SLIDING_MAX_DEPTH} で打ち切り、葉ノードは
 *       {@link #heuristic} で評価する</li>
 * </ul>
 */
public class Cpu {

    /**
     * CPU の難易度。
     * <ul>
     *   <li>{@link #EASY} … ランダム着手</li>
     *   <li>{@link #HARD} … ミニマックス法による最善手</li>
     * </ul>
     */
    public enum Difficulty { EASY, HARD }

    /** SLIDING モードでのミニマックス探索の最大深さ（プライ数）。 */
    private static final int SLIDING_MAX_DEPTH = 6;

    /** 終局時のスコア絶対値。ヒューリスティック値より大きくなるよう設定。 */
    private static final int TERMINAL_SCORE = 1000;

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
     * SLIDING モードでは深さ {@value #SLIDING_MAX_DEPTH} で打ち切る。
     *
     * @param game 現在のゲーム状態（手番が CPU の側）
     * @return 最善と判定されたセルインデックス
     */
    private int bestMove(Game game) {
        Game.Mark me = game.turn();
        int maxDepth = (game.mode() == Game.Mode.SLIDING)
                ? SLIDING_MAX_DEPTH
                : Integer.MAX_VALUE;
        int bestScore = Integer.MIN_VALUE;
        int bestIndex = -1;
        for (int i : game.emptyIndices()) {
            Game next = game.copy();
            next.place(i);
            int score = minimax(next, me, false, 1, maxDepth);
            if (score > bestScore) {
                bestScore = score;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    /**
     * ミニマックス再帰本体。終局または深さ上限まで探索し、{@code me} 視点の
     * スコアを返す。
     * <p>
     * 自分の手番（maximizing）では子ノードの最大値を、
     * 相手の手番（minimizing）では最小値を取る。
     * </p>
     *
     * @param game       評価対象の盤面（呼び出し側がコピー済みであること）
     * @param me         スコアを計算する基準となるプレイヤー
     * @param maximizing 現在の手番が {@code me} 側なら {@code true}
     * @param depth      現在の探索深さ（ルートが 0）
     * @param maxDepth   この値以上に達したら {@link #heuristic} で打ち切り
     * @return スコア。終局時は {@link #terminalScore}、
     *         深さ打ち切り時は {@link #heuristic} の結果
     */
    private int minimax(Game game, Game.Mark me, boolean maximizing, int depth, int maxDepth) {
        Game.Result r = game.result();
        if (r != Game.Result.ONGOING) {
            return terminalScore(r, me);
        }
        if (depth >= maxDepth) {
            return heuristic(game, me);
        }
        if (maximizing) {
            int best = Integer.MIN_VALUE;
            for (int i : game.emptyIndices()) {
                Game next = game.copy();
                next.place(i);
                best = Math.max(best, minimax(next, me, false, depth + 1, maxDepth));
            }
            return best;
        } else {
            int best = Integer.MAX_VALUE;
            for (int i : game.emptyIndices()) {
                Game next = game.copy();
                next.place(i);
                best = Math.min(best, minimax(next, me, true, depth + 1, maxDepth));
            }
            return best;
        }
    }

    /**
     * 終局状態を {@code me} 視点のスコアに変換する。
     *
     * @param r  終局時のゲーム結果（{@link Game.Result#ONGOING} を渡してはいけない）
     * @param me スコア基準となるプレイヤー
     * @return {@code me} の勝ち=+{@value #TERMINAL_SCORE}、
     *         負け=-{@value #TERMINAL_SCORE}、引き分け=0
     */
    private int terminalScore(Game.Result r, Game.Mark me) {
        if (r == Game.Result.DRAW) return 0;
        boolean meWon =
            (me == Game.Mark.MARU && r == Game.Result.MARU_WIN) ||
            (me == Game.Mark.BATSU && r == Game.Result.BATSU_WIN);
        return meWon ? TERMINAL_SCORE : -TERMINAL_SCORE;
    }

    /**
     * 非終局盤面に対する簡易評価。SLIDING モードで深さ上限に達したときに使う。
     * <p>
     * 8 ラインそれぞれについて、自分の駒数と相手の駒数を数え、
     * 相手の駒が混ざっていないラインのみスコア対象とする。
     * </p>
     * <ul>
     *   <li>自分 2 個 / 相手 0 個 → +10</li>
     *   <li>相手 2 個 / 自分 0 個 → -10</li>
     *   <li>自分 1 個 / 相手 0 個 → +1</li>
     *   <li>相手 1 個 / 自分 0 個 → -1</li>
     * </ul>
     *
     * @param game 評価対象の盤面
     * @param me   スコア基準となるプレイヤー
     * @return 評価値（プラスほど {@code me} 有利）
     */
    private int heuristic(Game game, Game.Mark me) {
        Game.Mark opp = (me == Game.Mark.MARU) ? Game.Mark.BATSU : Game.Mark.MARU;
        int score = 0;
        for (int[] line : Game.LINES) {
            int meCount = 0;
            int oppCount = 0;
            for (int idx : line) {
                Game.Mark c = game.cell(idx);
                if (c == me) meCount++;
                else if (c == opp) oppCount++;
            }
            if (meCount > 0 && oppCount > 0) continue;
            if (meCount == 2) score += 10;
            else if (oppCount == 2) score -= 10;
            else if (meCount == 1) score += 1;
            else if (oppCount == 1) score -= 1;
        }
        return score;
    }
}
