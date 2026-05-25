package com.example.marubatsu;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * JavaFX による〇× ゲームのエントリポイント兼 UI コントローラ。
 * <p>
 * 3×3 の盤面、難易度セレクト、New Game ボタン、ステータス表示で構成される。
 * プレイヤーは {@link Game.Mark#MARU}（先手）、CPU は {@link Game.Mark#BATSU}（後手）固定。
 * UI イベントはすべて JavaFX アプリケーションスレッド上で処理される。
 * </p>
 */
public class App extends Application {

    /** ゲーム状態（盤面・手番・勝敗判定）を保持するモデル。 */
    private final Game game = new Game();

    /** CPU 思考ルーチン。 */
    private final Cpu cpu = new Cpu();

    /** 9 マス分のセルボタン。インデックスは左上から右下へ 0〜8。 */
    private final Button[] cellButtons = new Button[9];

    /** 現在の手番や勝敗結果を文字で示すラベル。 */
    private final Label statusLabel = new Label();

    /** CPU 難易度（EASY / HARD）を選ぶドロップダウン。 */
    private final ComboBox<Cpu.Difficulty> difficultyBox = new ComboBox<>();

    /** ゲームモード（CLASSIC / SLIDING）を選ぶドロップダウン。 */
    private final ComboBox<Game.Mode> modeBox = new ComboBox<>();

    /** 人間プレイヤーに割り当てるマーク。 */
    private static final Game.Mark HUMAN = Game.Mark.MARU;

    /** CPU プレイヤーに割り当てるマーク。 */
    private static final Game.Mark CPU_MARK = Game.Mark.BATSU;

    /**
     * JavaFX ライフサイクルのエントリ。シーングラフを構築してウィンドウを表示する。
     * このメソッドは {@code launch()} から JavaFX アプリケーションスレッドで
     * 1 度だけ呼ばれる。
     *
     * @param stage JavaFX ランタイムが用意したプライマリステージ
     */
    @Override
    public void start(Stage stage) {
        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        grid.setAlignment(Pos.CENTER);
        grid.setPadding(new Insets(12));

        for (int i = 0; i < 9; i++) {
            Button b = new Button("");
            b.setPrefSize(96, 96);
            b.setFont(Font.font(40));
            final int index = i;
            b.setOnAction(e -> onCellClicked(index));
            cellButtons[i] = b;
            grid.add(b, i % 3, i / 3);
        }

        difficultyBox.getItems().addAll(Cpu.Difficulty.EASY, Cpu.Difficulty.HARD);
        difficultyBox.setValue(Cpu.Difficulty.HARD);

        modeBox.getItems().addAll(Game.Mode.CLASSIC, Game.Mode.SLIDING);
        modeBox.setValue(Game.Mode.CLASSIC);
        modeBox.setOnAction(e -> {
            game.setMode(modeBox.getValue());
            resetGame();
        });

        Button newGame = new Button("New Game");
        newGame.setOnAction(e -> resetGame());

        HBox top = new HBox(12,
                new Label("Mode:"), modeBox,
                new Label("CPU:"), difficultyBox,
                newGame);
        top.setAlignment(Pos.CENTER);
        top.setPadding(new Insets(12));

        statusLabel.setFont(Font.font(16));
        HBox bottom = new HBox(statusLabel);
        bottom.setAlignment(Pos.CENTER);
        bottom.setPadding(new Insets(12));

        BorderPane root = new BorderPane();
        root.setTop(top);
        root.setCenter(grid);
        root.setBottom(bottom);

        stage.setTitle("〇× ゲーム");
        stage.setScene(new Scene(root));
        stage.setResizable(false);

        resetGame();
        stage.show();
    }

    /**
     * セルボタンがクリックされたときのハンドラ。
     * <p>
     * プレイヤーの番でなければ無視する。着手後にゲームが継続している場合は、
     * ボードを一時的に無効化し、約 0.25 秒待ってから CPU の手を打つ。
     * 待ち時間は CPU が「考えている」演出のためで、ロジック上は不要。
     * </p>
     *
     * @param index クリックされたセルのインデックス（0〜8）
     */
    private void onCellClicked(int index) {
        if (game.turn() != HUMAN) return;
        if (!game.place(index)) return;
        render();
        if (game.result() != Game.Result.ONGOING) return;

        setBoardEnabled(false);
        PauseTransition pause = new PauseTransition(Duration.millis(250));
        pause.setOnFinished(e -> {
            int move = cpu.chooseMove(game, difficultyBox.getValue());
            if (move >= 0) game.place(move);
            render();
            setBoardEnabled(game.result() == Game.Result.ONGOING);
        });
        pause.play();
    }

    /**
     * 新しい対局を開始する。ゲーム状態をリセットし、勝ち筋ハイライトを消し、
     * UI を再描画してボードをクリック可能にする。
     */
    private void resetGame() {
        game.reset();
        render();
        setBoardEnabled(true);
    }

    /**
     * 現在のゲーム状態を UI に反映する。
     * <p>
     * 各セルについて以下を 1 回の {@code setStyle} で適用する:
     * </p>
     * <ul>
     *   <li>テキスト色 … 〇 = {@code #FF0000}、× = {@code #0000FF}</li>
     *   <li>背景色（優先順位: 勝ち筋 &gt; 消滅予告 &gt; なし）
     *     <ul>
     *       <li>勝ち筋の 3 マス … {@code #ffe680}（薄い金色）</li>
     *       <li>SLIDING モードで次に消えるマス … 半透明の {@code #FFFF00}</li>
     *     </ul>
     *   </li>
     *   <li>不透明度 … マーク有りのセルは {@code 1.0} を明示し、
     *       disabled 状態でのデフォルトの薄表示を打ち消す</li>
     * </ul>
     * 最後にステータスラベルを更新する。
     */
    private void render() {
        int[] winLine = game.winningLine();
        int vMaru = -1;
        int vBatsu = -1;
        if (game.mode() == Game.Mode.SLIDING && game.result() == Game.Result.ONGOING) {
            vMaru = game.nextToVanish(Game.Mark.MARU);
            vBatsu = game.nextToVanish(Game.Mark.BATSU);
        }

        for (int i = 0; i < 9; i++) {
            Game.Mark m = game.cell(i);
            cellButtons[i].setText(switch (m) {
                case MARU -> "〇";
                case BATSU -> "×";
                case EMPTY -> "";
            });
            cellButtons[i].setDisable(m != Game.Mark.EMPTY);

            StringBuilder style = new StringBuilder();
            if (m == Game.Mark.MARU) {
                style.append("-fx-text-fill: #FF0000; -fx-opacity: 1.0;");
            } else if (m == Game.Mark.BATSU) {
                style.append("-fx-text-fill: #0000FF; -fx-opacity: 1.0;");
            }

            boolean isWin = false;
            if (winLine != null) {
                for (int idx : winLine) {
                    if (idx == i) { isWin = true; break; }
                }
            }
            if (isWin) {
                style.append("-fx-background-color: #ffe680;");
            } else if (i == vMaru || i == vBatsu) {
                style.append("-fx-background-color: rgba(255,255,0,0.4);");
            }
            cellButtons[i].setStyle(style.toString());
        }
        statusLabel.setText(statusText());
    }

    /**
     * 現在のゲーム状態に対応する日本語のステータス文字列を返す。
     *
     * @return 「あなたの番 (〇)」「CPU の番 (×)」「あなたの勝ち！」
     *         「CPU の勝ち」「引き分け」のいずれか
     */
    private String statusText() {
        return switch (game.result()) {
            case ONGOING -> game.turn() == HUMAN ? "あなたの番 (〇)" : "CPU の番 (×)";
            case MARU_WIN -> HUMAN == Game.Mark.MARU ? "あなたの勝ち！" : "CPU の勝ち";
            case BATSU_WIN -> CPU_MARK == Game.Mark.BATSU ? "CPU の勝ち" : "あなたの勝ち！";
            case DRAW -> "引き分け";
        };
    }

    /**
     * ボード全体のクリック可否を切り替える。
     * <p>
     * {@code enabled=true} でも、既に駒が置かれているマスは押せないままにする
     * （描画上クリックさせる意味が無いため）。
     * </p>
     *
     * @param enabled {@code true} なら空きマスを押せる状態にする
     */
    private void setBoardEnabled(boolean enabled) {
        for (int i = 0; i < 9; i++) {
            cellButtons[i].setDisable(!enabled || game.cell(i) != Game.Mark.EMPTY);
        }
    }

    /**
     * JVM エントリポイント。JavaFX ランタイムを起動して
     * {@link #start(Stage)} を呼び出す。
     *
     * @param args コマンドライン引数（未使用）
     */
    public static void main(String[] args) {
        launch(args);
    }
}
