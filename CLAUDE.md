# Lexicon Quest Android

個人利用の英語学習 Android アプリ(Kotlin / Jetpack Compose)。仕様は `docs/SPEC.md` が唯一の根拠。作業前に必ず読む。

## 作業ルール
- 仕様にないこと、矛盾すること、不明なことは、実装前に質問する。推測で補わない。
- 決定を変えるときは、先に `docs/SPEC.md` を更新する。
- `legacy/index.html` は参照専用。編集しない。
- 一度に大きく変えない。小さな単位で実装し、`./gradlew test` と `./gradlew assembleDebug` が通ってからコミットする。
- コミットメッセージは短い日本語か英語で、何を変えたかを1行目に書く。

## 環境(Windows と Kubuntu の両方で動くこと)
- ビルドは `./gradlew` のみ。`.bat` / `.ps1` / `.sh` の独自スクリプトを作らない。
- 補助ツールは `tools/` の Python(標準ライブラリのみ)。
- ファイル名の大文字小文字だけが違うファイルを作らない。パスは `/` 区切りか `pathlib`。
- 改行は LF(`.gitattributes` と `.editorconfig` に従う)。

## 秘密情報
- Azure のキーとリージョンは `local.properties` だけに置く。ソース、ログ、コミット、チャットに出さない。
- `ANTHROPIC_API_KEY` は使わない。

## 構成の要点
- `core`: Android 非依存の純 Kotlin(間隔反復、連続日数、報酬、出題生成)。単体テストを必ず付ける。
- `pronunciation`: 他モジュールに依存しない独立モジュール。専用DBを持つ。
- データは `assets/` の JSON。語・要素・パック・単元は固定IDを持つ。IDは変更・再利用しない。

## 現在の段階
SPEC.md の「11. マイルストーン」を順に進める。最初は 1(リポジトリ、環境、データのJSON変換)。
