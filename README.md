# marubatsu (〇× ゲーム)

JavaFX で作った 1 人用の〇×（三目並べ）ゲーム。プレイヤー（〇）対 CPU（×）で対戦できる Windows デスクトップアプリです。

## 仕様

### ゲームルール
- 3×3 の盤面で先に縦・横・斜めのいずれかを 3 つそろえた側が勝ち
- 全マスが埋まって誰も揃わなければ引き分け
- プレイヤーは **〇（先手）**、CPU は **×（後手）** 固定

### 機能
- セルをクリックして着手 → 約 0.25 秒後に CPU が応手
- 勝敗が決まったライン（3 マス）を黄色でハイライト
- 上部 `CPU:` ドロップダウンで難易度切替
  - **EASY** … 空きマスからランダムに選ぶ
  - **HARD** … ミニマックス法で最善手を選ぶ（理論上負けない）
- `New Game` ボタンで盤面リセット
- ゲーム状態はメモリ上のみ（アプリを閉じると消える）

### 画面
- タイトル: `〇× ゲーム`
- 上段: 難易度セレクト + New Game ボタン
- 中央: 3×3 のセルボタン（96×96 px）
- 下段: ステータス表示（手番 / 勝敗 / 引き分け）

## 技術スタック

| 項目 | バージョン / 内容 |
| --- | --- |
| 言語 | Java 20 |
| UI | JavaFX 20.0.2 (`javafx.controls`) |
| ビルド | Gradle 8.5（Wrapper 同梱） |
| プラグイン | `application`, `org.openjfx.javafxplugin` 0.1.0 |
| 依存解決 | Maven Central |

## ディレクトリ構成

```
marubatsu/
├── build.gradle              # ビルド設定（Java 20 / JavaFX）
├── settings.gradle           # プロジェクト名
├── gradlew / gradlew.bat     # Gradle Wrapper 起動スクリプト
├── gradle/wrapper/           # Wrapper 本体
└── src/main/java/com/example/marubatsu/
    ├── App.java              # JavaFX エントリ・UI 全般
    ├── Game.java             # 盤面状態・手番・勝敗判定
    └── Cpu.java              # CPU AI（ランダム / ミニマックス）
```

## 前提

- **JDK 20 以上** がインストールされていること（`java -version` / `javac -version` で確認）
- Windows 10 / 11（他 OS でも JavaFX が動けば可）
- 初回ビルド時はインターネット接続が必要（Gradle 配布物と JavaFX 依存を取得するため）

## ビルド方法

プロジェクトルート（このファイルがあるディレクトリ）で実行します。Gradle 本体は Wrapper が自動取得するので、別途インストール不要です。

```powershell
# Windows (PowerShell / cmd)
.\gradlew.bat build
```

```bash
# bash (Git Bash など)
./gradlew.bat build
```

- 成果物 JAR: `build/libs/marubatsu-0.1.0.jar`
- 配布アーカイブ: `build/distributions/marubatsu-0.1.0.zip` / `.tar`
  - 展開して `bin/marubatsu.bat`（または `bin/marubatsu`）で起動可能

テストは現状無いので `-x test` は不要です。

## 起動方法

### 開発時に起動（推奨）

```powershell
.\gradlew.bat run
```

`application` プラグインが JavaFX モジュールパスを含めて `com.example.marubatsu.App` を起動します。ウィンドウを閉じるとプロセスが終了します。

### 配布物から起動

```powershell
.\gradlew.bat installDist
.\build\install\marubatsu\bin\marubatsu.bat
```

## クリーン

```powershell
.\gradlew.bat clean
```

`build/` 以下を削除します。Wrapper キャッシュ（`~/.gradle/`）は残ります。

## 補足: コードの読みどころ

- 勝敗判定は [src/main/java/com/example/marubatsu/Game.java](src/main/java/com/example/marubatsu/Game.java) の `LINES` 定数（8 ライン）と `result()` メソッド
- CPU の思考は [src/main/java/com/example/marubatsu/Cpu.java](src/main/java/com/example/marubatsu/Cpu.java) の `minimax()`。〇× は探索空間が小さいので枝刈りなしの全探索でも一瞬で終わります
- UI と CPU 着手の間に `PauseTransition` で 0.25 秒の待ちを入れて「考えている感」を出しています（[App.java](src/main/java/com/example/marubatsu/App.java) の `onCellClicked`）
