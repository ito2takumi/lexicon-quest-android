# Lexicon Quest Android 仕様書

版: 1.0(初版) / 対象: 個人利用の英語学習アプリ(Android)

この文書は、Claude Code が実装の根拠とする唯一の仕様である。矛盾や不明点があれば実装前に質問し、勝手に補わない。決定事項の変更はこの文書を先に更新する。

---

## 1. 目的と範囲

### 1.1 目的
Web版 Lexicon Quest(`legacy/index.html`、単一HTML、約1,660行)の次の3機能を Kotlin のネイティブ Android アプリとして作り直し、独立した発音練習モジュールを新規に加える。

1. Word Components(接頭辞・語根・接尾辞の学習)
2. Vocabulary Lab(語彙パック、単語帳、復習。診断テストは tools が生成するブラウザ用の HTML で受け、結果をアプリに取り込む)
3. Rewards(XP、連続日数、ランク、テーマ、アバター)
4. 発音モジュール(新規。Azure Pronunciation Assessment による音素単位の採点と弱点練習)

### 1.2 非目標
- Number Listening、Library は移植しない(Web版の `num`、`lib` 画面)。
- Google Play での公開、アカウント機能、クラウド同期、広告、課金は扱わない。
- 日本人学習者に特化した誤り分類は行わない(汎用の音素評価のみ)。

### 1.3 前提
- 利用者は1人(開発者本人)。1日の利用はアプリを開いて約30分、発話は正味で数分。
- 発音以外はすべて端末内で完結し、オフラインで動く。例外として、語の写真だけはネットに接続しているときに表示する(5.8)。ネットがなくても写真が出ないだけで、他の機能は変わらない。
- 英語の手本は米音(General American, `en-US`)。
- リポジトリは Public。個人の進捗データ、バックアップの実データ、キー類は絶対にコミットしない(4.1、8.2)。
- 動作確認は Android の実機だけで行う。エミュレータ(AVD)は作らない。
- Web版は、Android版が使えるようになるまで使い続ける(8.5)。

---

## 2. 技術構成

| 項目 | 内容 |
|---|---|
| 言語 | Kotlin(最新の安定版) |
| UI | Jetpack Compose + Material 3。独自のテーマで Duolingo 風の見た目にする |
| 最低 SDK | 26。Azure Speech SDK(Android、`com.microsoft.cognitiveservices.speech:client-sdk`、確認時点の最新 1.53.1)の公式ドキュメントには最低 API の明記がなく、公式の Android クイックスタートは API 26 を指定しているため、26 のままとする(2026-12-02 確認) |
| compileSdk / targetSdk | 37.2 / 37(Compose 1.13 が compileSdk 37.1 以上を要求するため) |
| パッケージ名 | `io.github.ito2takumi.lexiconquest`(applicationId と namespace。最初のインストール後は変更しない) |
| 状態・永続化 | Room(進捗・復習・単語帳)、DataStore(設定) |
| 非同期 | Kotlin Coroutines / Flow |
| データ形式 | `assets/` の JSON(kotlinx.serialization) |
| 読み上げ | Android 標準 `TextToSpeech`(米英語) |
| 発音評価 | Azure Speech SDK for Java/Kotlin(Pronunciation Assessment) |
| ビルド | Gradle(Kotlin DSL、Version Catalog、Gradle Wrapper) |
| DI | 手動(`AppContainer`)。DIフレームワークは使わない |
| テスト | JVM 単体テスト(JUnit)。ロジックは Android 非依存のモジュールに置く |
| ツール類 | Python 3(標準ライブラリのみ)。`tools/` に置く |

---

## 3. リポジトリ構成

```
lexicon-quest-android/
├─ CLAUDE.md                  # Claude Code への短い作業ルール
├─ docs/
│  └─ SPEC.md                 # この文書
├─ legacy/
│  └─ index.html              # Web版(参照専用、編集しない)
├─ tools/                     # データ変換・検証スクリプト(Python)、診断HTMLの生成
├─ third_party/cmudict/       # CMUdict のデータとライセンス(5.7)
├─ third_party/material-symbols/ # アイコンのライセンスと取得元(6.1)
├─ app/                       # アプリ本体(ナビゲーション、AppContainer)
├─ core/                      # 純Kotlin(Android非依存): 間隔反復、連続日数、報酬、出題生成
├─ data/                      # Room、JSONローダ、バックアップのインポート/エクスポート
├─ designsystem/              # テーマ、共通コンポーネント(発音モジュールからも参照可)
├─ feature-components/        # Word Components
├─ feature-vocab/             # Vocabulary Lab
├─ feature-rewards/           # Rewards
├─ pronunciation/             # 発音モジュール(独立。7章を参照)
├─ gradle/libs.versions.toml
├─ .gitattributes / .editorconfig / .gitignore
└─ local.properties           # Git管理外(SDKパス、Azureキー)
```

依存の向き: `app` → `feature-*` / `pronunciation` → `core` / `data` / `designsystem`。`pronunciation` は `core`・`data`・`feature-*` に依存しない(`designsystem` のみ可)。

---

## 4. 開発環境(Windows → Kubuntu 移行を前提にする)

目標は、OSを変えてもリポジトリをcloneして `local.properties` を作り直すだけで同じ状態に戻ること。

### 4.1 原則
- ビルドは `./gradlew`(Gradle Wrapper)のみを入口にする。`.bat` / `.ps1` / `.sh` の独自スクリプトを作らない。補助処理は Gradle タスクか Python(`tools/`)にする。
- ファイル名は大文字小文字を区別して扱う(Linuxは区別する)。大文字小文字だけが違うファイルを作らない。Kotlin のファイル名はクラス名と一致させる。
- パスはコード内で `/` 区切りか `pathlib` を使い、OS固有のパスを書かない。
- マシン固有の設定は `local.properties` に閉じ込める。Gitに入れない。
- リポジトリは Public。進捗データ、バックアップの実データ(`private/`、`.gitignore` 済み)、キー類はコミットしない。テストデータは架空の値で作り、`tools/fixtures/` に置く。
- 動作確認は実機(USB デバッグ)だけで行う。エミュレータ(AVD)は作らない。
- JDK は Android Studio 同梱のものを使う(別途インストールしない)。

### 4.2 `.gitattributes`
```
* text=auto eol=lf
*.bat text eol=crlf
*.png binary
*.jpg binary
```

### 4.3 `.editorconfig`
```
root = true
[*]
charset = utf-8
end_of_line = lf
insert_final_newline = true
indent_style = space
indent_size = 4
[*.{json,yml,yaml,md,kts}]
indent_size = 2
```

### 4.4 `.gitignore`(要点)
`local.properties`、`.gradle/`、`build/`、`.idea/`(共有する設定以外)、`*.jks`、`*.keystore`、`captures/`

### 4.5 `local.properties`(各マシンで作る)
```
sdk.dir=<Android SDKのパス>
azure.speech.key=<Azure Speech のキー>
azure.speech.region=<リージョン。例: japaneast>
release.storeFile=<署名の鍵ファイル(.jks)の絶対パス。区切りは / >
release.storePassword=<鍵ファイルのパスワード>
release.keyAlias=<鍵の別名>
release.keyPassword=<鍵のパスワード>
```
`app/build.gradle.kts` が読み取り、`BuildConfig` に渡す。キーをソース・ログ・コミットに出さない。
- リリース版の署名(`./gradlew assembleRelease`): `release.*` の4つがそろっているときだけ、その鍵で署名する。鍵ファイルはリポジトリの外に置き、コミットしない(`.gitignore` で `*.jks` を除外)。どのマシンでも同じ鍵ファイルを使う(署名が変わると上書きできず、入れ直しで端末のデータが消えるため)。鍵ファイルとパスワードは別に保管する。
- リリース版はコードの縮小(R8)をしない(Azure Speech SDK と Room の反射を壊さないため)。
- 普段使うのはリリース版。更新は `./gradlew assembleRelease` の APK を `adb install -r` で上書きする(データは残る)。開発版(debug)は ID が `io.github.ito2takumi.lexiconquest.debug`、名前が「Lexicon Quest (dev)」の別アプリとして入り、リリース版のデータに触れない。実機での動作確認は開発版で行う。

### 4.6 Windows での準備
1. Android Studio(安定版)をインストールする。
2. Git for Windows をインストールし、GitHub には SSH 鍵か `gh auth login` で認証する。
3. Claude Code はターミナルから起動する方式に統一する(Desktop アプリの GUI に依存しない)。インストールは公式手順に従う。ログインは Claude の契約アカウントで行い、環境変数 `ANTHROPIC_API_KEY` は設定しない。
4. スマホの開発者向けオプションで USB デバッグを有効にする。

### 4.7 Kubuntu での準備(移行時)
1. Android Studio を JetBrains Toolbox か tar.gz で入れる。
2. `adb` の udev ルールを入れる(`android-sdk-platform-tools-common` など)。ユーザーを必要なグループに追加する。
3. `git clone` → `local.properties` を作成 → `./gradlew assembleDebug` が通ることを確認する。
4. Claude Code は同じ手順(ターミナルから `claude`)で動く。
(エミュレータは作らないので、KVM の設定は不要。)

### 4.8 Python ツール
- Python 3.10 以上。外部パッケージは使わない(標準ライブラリのみ)。
- 実行は `python tools/<name>.py`(Windows は `py`、Linux は `python3` で可)。

---

## 5. データ仕様

すべてのデータは `app/src/main/assets/` の JSON。各ファイルに `schemaVersion` を持つ。**語・要素・パック・単元はすべて固定ID**を持ち、組み替えても進捗が壊れないようにする。表示順や単元への所属はIDとは独立に変更できる。

### 5.1 ID規則
| 対象 | 形式 | 例 |
|---|---|---|
| 要素(接頭辞・語根・接尾辞) | `el_<ascii小文字>`(同じ表記で意味が違う要素は `el_<表記>_<意味の短い英語>`) | `el_anti`, `el_ology`, `el_in_not`, `el_in_into` |
| 単元 | `un_<level>_<kind>_<番号>` | `un_2_root_01` |
| 語彙 | `wd_<ascii小文字>`(句の空白・記号は `_`。同綴りの別語義は `wd_<語>_2`。米式つづりから作る) | `wd_ductile`, `wd_take_issue_with` |
| ユーザー追加語(データにない語) | `uw_<ascii小文字>`(空白・記号は `_`。衝突したら `_2`, `_3`…) | `uw_zephyrine` |
| パック | `pk_<slug>`(英語の名前から作る) | `pk_steel`, `pk_academic_adjectives` |
| 診断から作るパック(保存しない。結果から毎回作る) | `dg_<分野ID>`、まとめは `dg_scattered` | `dg_agriculture` |
| 分野 | 英語の短い小文字1語(5.3の表) | `anthropology`, `space` |
| 文脈問題 | `cx_<3桁>` | `cx_001` |
| 練習文(発音) | `ps_<3桁>` | `ps_001` |

一度付けたIDは変更しない。削除した場合も欠番にする(再利用しない)。

### 5.2 Word Components(`components.json`)
```
{
  "schemaVersion": 1,
  "levels": [ { "level": 1, "name": "Beginner", "goal": "..." }, ... ],   // 6段階
  "units":  [ { "id": "un_1_pre_01", "level": 1, "kind": "p|r|s|o",
                "title": "...", "elementIds": ["el_un", ...] } ],
  "elements": [ { "id": "el_anti", "forms": ["anti-", "ant-"], "meaning": "against; opposite",
                  "kind": "p|r|s", "origins": ["latin|greek|oe|other", ...],
                  "examples": [ { "word": "antibiotic", "bracket": "[anti]biotic",
                                  "gloss": "medicine against bacteria", "ipa": "ˌæntibaɪˈɑtɪk" } ] } ]
}
```
- 例語の `ipa` は 5.7 の方法で `tools/` が生成する。
- `origins` はタグの配列として持ち、単元名にはしない。起源が2つあるもの(例: `tri-` はラテン語とギリシャ語、`-er/-or` は英語本来とラテン語)は両方を、主なものを先に入れる。フランス語経由などで源がはっきりしないものは `other`。
- 単元名から起源がわからない要素の起源は、`tools/extract_legacy.py` の `ORIGIN_BY_ID` で付ける。
- 同じ要素は全体で1項目にする(例: `anti-`、`trans-`、`sub-`、`fore-`、`-ology` はそれぞれ1つ)。複数の起源や意味は `meaning` に集約するか、`notes` に書く。
- 重複の判定は、ハイフンの位置を含めた表記で行う(接頭辞 `ant-` と接尾辞 `-ant` は別物)。重複の一覧は `python tools/extract_legacy.py duplicates` で出す。
- まとめ方:
  - 表記は両方を合わせる(例: `anti-` + `anti-/ant-` → `anti-/ant-`)。
  - 意味は両方を `; ` で合わせ、同じ語句は1回にする。低いレベル側の意味を先に置く(例: `fore-` → `ahead of time; before`)。
  - レベルは、先に出てくる低いほうにする。
  - 起源タグも合わせる(例: `fore-` に `oe` を付ける)。
  - 例語はすべて残す。
- 表記が同じでも意味が違うものは、別の要素にする(`in-/im-`「not」と `in-/im-/en-`「in; into」→ `el_in_not` と `el_in_into`)。
- 要素は `legacyKeys`(Web版の復習キー `e:<単元番号>:<表記>` の配列)を持ち、インポート(8.3)の対応表に使う。
- `components.json` は `python tools/extract_legacy.py components` で生成する(手で編集しない)。
- 現状(初版): 単元は Web版の22単元とそのレベル配置(`CURR`)をそのまま使い、まとめた要素は低いレベル側の単元に置く。ラテン語根の頻度順の再配置は未着手(12章)。
- 増量はしない。現在の要素(226)の重複整理が目的。例語は削らず、現状のもの(2〜3語、まとめた要素ではそれ以上)を維持する。
- 単元は6レベル(Beginner / Intermediate / Bridge(Upper-Intermediate) / Advanced / Expert / Virtuoso)に再配置する。ラテン語根は I/II/III などの区分をやめ、頻度順にレベル分けする。

### 5.3 Vocabulary Lab(`vocab_words.json`、`vocab_packs.json`、`context_items.json`)

**語彙**
```
{ "id": "wd_ductile", "headword": "ductile", "pos": "adj|noun|verb|adv|phrase",
  "definition": "able to be drawn out into thin wire",
  "example": "Copper is [ductile], so it is ideal for electrical wire.",
  "etymology": "Latin ducere (to lead)",        // 空可
  "domain": "engineering" | null,               // 分野ID(下の表)。分野のない語(gap・文脈など)は null
  "difficulty": 1|2|3,                          // 易・中・難
  "inDiagnosticPool": true|false,               // 診断のプールに入る語か
  "ipa": "ˈdʌktəl",                             // 5.7 で生成
  "breakdown": {                                // 語の分解。なければ null
    "text": "duct (lead) + -ile (able to be)" | null,   // 手書きの説明(あれば優先して表示)
    "parts": [ { "text": "duct", "meaning": "lead", "elementId": "el_duct" | null } ] },
  "legacyHeadwords": ["artefact"],              // Web版のつづりが違う場合のみ(8.3 の対応づけに使う)
  "legacyDiagnosticIndex": 0,                   // Web版の診断の添字(0〜299。8.1 の lqd2 の対応づけに使う)。Web版の診断の語のみ
  "context": "A researcher maps how ...",       // 場面を説明する一文(In context)。なければ省略
  "figure": "parents → child ← extended family",// 流れ図の元の文(→ ← ↔ で区切る)。なければ省略
  "plot": { "caption": "...", "shapes": [ { "t": "path|circle|rect|ellipse|text", "cls": "plot|axis|guide|spot|water|reef|sun", ... } ] }, // 概念図(5.8、座標は 460×160)。なければ省略
  "photo": { "topic": "Atoll", "url": "...", "link": "..." } } // 写真(5.8)。url/link は固定の画像がある語のみ
```
- `vocab_words.json` は `{ schemaVersion, domains: [{id, name}], words: [...] }`(分野の表示名も持つ)。
- `vocab_words.json`・`vocab_packs.json`・`context_items.json` は `python tools/build_vocab.py` で生成する(手で編集しない)。元データは `legacy/index.html` と `tools/vocab_src/`(Web版の語の品詞・難易度・米式つづりは `meta.tsv`、Web版の語の定義の書き直しと例文の追加は `existing_edits.tsv`)。
- Web版の定義のうち、長すぎるもの・専門的すぎるもの(式や記号を含むもの、診断の4択で長さから正解が推測できるもの)は、既存の短い書き方(小文字で始め句点なし、30〜50字程度)に合わせて書き直す。
- 語の分解の `elementId` は、区切った部分が Word Components の要素の表記(ハイフンの位置を含む)と一致するときだけ付ける。Web版が分解用に足していた要素(`duct` など、Word Components にないもの)は意味だけを持つ。
- 定義・例文は自作する。辞書や他サイトの文面を転載しない。
- 例文中の `[...]` は対象語の位置を示す(穴埋め問題に使う)。すべての語に例文を付ける。
- 見出し語は米式のつづりにする(英語の手本が米音のため)。Web版の英式のつづり(`artefact`、`haemorrhage` など)は `legacyHeadwords` に残す。
- 語の分解: Web版は「区切り方」(`CBX`)と「手書きの説明」(`BREAKDOWN_ROWS`)を語ごとに持ち、各部分の意味は要素一覧から実行時に引いていた。新アプリでは `tools/` がこの計算を先に行い、結果を `breakdown` に入れる(アプリは計算しない)。新しく書く語は、要素に分けられる語だけ区切り方を書き、分けられない語は `breakdown: null`(語源で補う)。

**分野(25)**
| ID | 名前 | ID | 名前 | ID | 名前 |
|---|---|---|---|---|---|
| `anthropology` | Anthropology | `archaeology` | Archaeology | `chemistry` | Chemistry |
| `geology` | Geology | `space` | Space Science | `physics` | Physics |
| `biology` | Biology | `ecology` | Ecology & Environment | `medicine` | Medicine & Anatomy |
| `genetics` | Genetics & Evolution | `psychology` | Psychology | `linguistics` | Linguistics |
| `sociology` | Sociology & Education | `economics` | Economics & Finance | `politics` | Politics & Law |
| `philosophy` | Philosophy & Logic | `mathematics` | Mathematics & Statistics | `computing` | Computing & Technology |
| `engineering` | Engineering & Metallurgy | `architecture` | Architecture & Urban Planning | `meteorology` | Meteorology & Climate |
| `oceanography` | Oceanography & Geography | `agriculture` | Agriculture & Food | `arts` | Arts & Literature |
| `history` | History & Religion | | | | |

**パック**
```
{ "id": "pk_steel", "title": "Steel & Metalworking",
  "group": "foundation|field|gap|phrase|context",
  "domain": "engineering" | null, "wordIds": ["wd_ore", ...], "legacyIds": ["0"] }
```
- Web版のパックの種類: 基礎 `0`〜`3` → `foundation`、分野 `e0`〜`e6` → `field`、`g0`〜`g2` → `gap`、`g3`(Fixed Phrases)・`g4`(Collocations)→ `phrase`、`ielts-context` → `context`。
- 1レッスン = 6語。語の追加で区切りが変わっても、進捗は語単位の復習状態から計算する(5.6を参照)。
- 文脈パック(`context`)は後述の言い換え問題を使う。

**文脈問題(`context_items.json`)**
```
{ "id": "cx_001", "wordId": "wd_bear_on", "note": "...",    // 句と定義は語(vocab_words)の側に持つ
  "sentence": "The soil samples [bear on] the debate...",
  "correct": "The samples are relevant to the debate.",
  "distractors": ["...", "...", "..."] }
```

**診断のプール**
- プールは800語(25分野 × 32語)。既存の診断300語(各分野12語)と、新しく書く500語(各分野20語)で作る。`inDiagnosticPool: true` の語がプール。
- 各分野の32語は、難易度が易・中・難 = 12:12:8。既存の12語に難易度を付けたうえで、新しい20語で配分を埋める。
- 難易度の目安: 易 = 教養のある一般読者が知っている学術語、中 = その分野の基本用語、難 = 専門的・まれな語。
- 固定のセット(A/B/C)は作らない。診断は2段階で、毎回プールから選ぶ(6.3)。

**増量目標**
- 診断のプール: 現状300 → 800(新しい語500。既存300語には例文を書き足す)。
- 学習用のパック語と文脈問題の増量は M3 では行わない(診断で間違えた語のパックが学習の材料になるため)。必要かどうかは使ってから決める(12章)。
- `tools/validate_vocab.py` で次を検査する: ID重複、同一見出し語の重複、定義の欠落、例文に `[...]` がないもの、IPA の欠落、診断プールの分野ごとの語数(32)と難易度の配分(12:12:8)、プールの語に分野があること。

### 5.4 練習文(`passages.json`)
```
{ "id": "ps_001", "title": "...", "text": "…約70語…", "wordCount": 68,
  "topic": "daily|science",
  "genre": "narrative|news|opinion|explanation|procedure",
  "phonemeCoverage": { "TH": 5, "DH": 7, ... } }   // tools が生成する
```
- 約70語(65〜80語)。英語は米音を前提にし、語彙は一般的なものにする。
- 話題は、日常の話題と科学ニュース風の話題をおよそ半々にする。文章は自作する(既存の教材を写さない)。
- `tools/check_passage_coverage.py` が CMUdict で音素出現数を数え、`phonemeCoverage` を生成する。39音素すべてが、全練習文の合計で十分に(各音素が少なくとも10回以上)出るようにする。
- 原文は `tools/passages_src.json`(手書き)。`tools/check_passage_coverage.py` が検査(ID の重複、語数 65〜80、全語が CMUdict にあること、音素の合計)をして、`pronunciation/src/main/assets/passages.json` を書き出す。発音モジュールの独立(7.1)のため、このファイルは発音モジュールの assets に置く。
- `wordCount` と `phonemeCoverage` は、語を英字とアポストロフィの並びで区切って数える(ハイフンは区切り)。音素は ARPAbet の強勢の数字を除いた記号。

### 5.5 保存する状態(Room)
- `UserStats`: xp, streak, bestStreak, lastActiveDate, freezeCount, grantedFreezeKeys, theme, avatar
  - avatar は ID(`whale` / `dolphin` / `owl` / `fox` / `dragon` / `eagle` / `butterfly`)。
- `UnitProgress`: unitId, completions(0〜5)
- `LevelCheckpoint`: level, passed
- `PackLessonProgress`: packId, lessonIndex, done
- `ReviewItem`: key(`el:<elementId>` または `wd:<wordId>`。wordId は `wd_…` か `uw_…`)、exposedDay, stage(0〜5)、dueDay
- `WordBank`: wordId(`wd_…` か `uw_…`)、headword、definition、example。期限は持たない(並び順は `ReviewItem` の dueDay を使う。6.3)
- `DiagnosticResult`: sessionId(受験ごとの ID。同じ受験を再び取り込んだときは、回答の多いほうで置き換える。Web版から引き継いだ分は `legacy`)、source(`html` = 診断HTML、`legacy` = Web版から引き継ぎ)、takenAt(引き継ぎ分は空)、finished(最後まで受けたか)、domainLevels(分野ID → `weak` / `normal` / `strong`。引き継ぎ分は空)、answers(wordId → 段階(1 / 2。引き継ぎ分は 1)と回答(`c` 正解 / `u` わからない / 選んだ誤答の wordId。Web版から引き継いだ分は選んだ定義の文字列))
- `LegacyUnmapped`: Web版から引き継いだが新IDに対応づけられなかった復習項目。originalKey(`e:…` / `v:…` の原文)、t、n、due。捨てずに保持し、一覧で確認できるようにする(DB 版3で追加)
- 日付は端末のローカル日付を整数の日数(エポックからの日数)で持つ。

### 5.6 進捗の再計算ルール
パックのレッスン完了や単元の「点」は保存値だけに頼らず、必要なときに復習状態から再計算できるようにする(語や単元の組み替えで保存値が合わなくなるのを避ける)。

### 5.8 図と写真(Web版から移す)
- 種類: ① 写真(約190語。Web版の `MEDIA_ROWS` と `PHOTOS`)、② 概念図(19語。Web版の `plotted`。SVG の図形)、③ 流れ図(約400語。Web版の `CONTEXT_ROWS`・`EXTRA_ROWS` の図の文。箱と矢印)。あわせて「In context」の一文も移す。
- ②③と一文は `tools/build_vocab.py` が JSON(語の `plot`・`figure`・`context`、Word Components の例語の `plot`・`photo`)に入れ、オフラインで表示する。②は Web版の式の中に JavaScript の繰り返しがあるため、一度だけ展開して `tools/vocab_src/legacy_plots.json` に置き、以後はそれを元データとする。
- ① 写真は、表示するときにネットから取得する(Web版と同じ)。固定の URL がある語はその画像を、それ以外は Wikipedia の API(`pageimages`、幅480px)で `topic` の記事の画像を取る。
  - 端末に保存しない(Web版と同じ)。表示中だけメモリに置く。ネットがない・取得できないときは写真の枠を出さない。
  - 出典: 画像の下に、出典(Wikipedia の記事、または固定の画像の出典ページ)へのリンクを置く。
- 表示する場所: 語彙の学習カードと正誤表示のカード、Word Components の正誤表示のカード(例語に写真・図があるとき)。
- 教科書(OpenStax)と Cambridge Dictionary へのリンクは移さない。

### 5.7 発音記号(IPA)と CMUdict
- 語彙と Word Components の例語の IPA は、`tools/` が生成して JSON に入れる(オフラインで表示するため)。
- 探す順: ① CMUdict(最初の発音) → ② Web版の `IPA` 表 → ③ `tools/` に置く手書きの表。新しい語で ①② にないものは手書きの表に足す。句は語ごとの IPA を空白でつなぐ。
- CMUdict の ARPAbet から IPA への変換は 7.3 の表を使う。強勢のない `AH` は `ə`、強勢のある `AH` は `ʌ`。`ER` は強勢ありが `ɝ`、なしが `ɚ`。強勢記号(`ˈ` `ˌ`)は音節の頭に置く(音節の区切りは子音をなるべく後ろの音節に付ける)。表示用に `R` は `r` と書く。
- CMUdict は `third_party/cmudict/` に、データファイル・ライセンス・取得元(リポジトリと commit)と一緒に置く。発音モジュール(7.5)もここから使う。
- ライセンス: CMUdict は BSD 2条項に近いライセンス(研究・商用とも自由、再配布可)。再配布の条件として著作権表示と免責文を残す。リポジトリには `third_party/cmudict/LICENSE` を置き、アプリにはライセンス表示の画面(9章)を設ける。

---

## 6. 機能仕様(Web版の挙動に合わせる)

### 6.1 共通
- ホーム: モジュールのカード(Word Components / Vocabulary Lab / 発音練習 / Rewards)。ヘッダーに連続日数とXP、タップでRewardsへ。
- 見た目: Web版の配色を踏襲する(緑 `#58cc02`、青 `#1cb0f6`、黄 `#ffc800`、赤 `#ff4b4b`)。ライト/ダーク両対応。
- アイコン(Web版の絵文字はすべてやめる。端末ごとに見た目が違い、色や線の太さもそろわないため):
  - 機能・状態のアイコンは **Material Symbols(Rounded)** にそろえる。`python tools/fetch_icons.py` が取得元の commit を固定して取得し、`designsystem` のベクター画像(`res/drawable/ic_*.xml`)に変換する。コードからは `LqIcon` で使う。ライセンスは Apache 2.0(`third_party/material-symbols/`、ライセンス表示の画面にも載せる)。
  - 対応: Word Components = extension、Vocabulary Lab = menu_book、発音 = mic、Rewards = emoji_events、連続日数 = local_fire_department、XP = bolt、ハート = favorite、失敗 = heart_broken、鍵 = lock、王冠(5回達成・パック完了) = workspace_premium、チェックポイント = flag / 合格 = military_tech、復習 = history、用語集 = library_books、診断 = quiz、単語帳 = bookmarks、診断で間違えた語 = target、正解/誤答 = task_alt・check / close、再出題 = replay、完了 = emoji_events、なし = celebration。
  - 単元とパックは絵柄を持たない。タイルの目印は文字(バッジ)にする。単元: 最初の要素の表記(例 `un-`)を種類の色の上に表示(接頭辞 = 青、語根 = 緑、接尾辞 = 紫、古英語 = 金)。パック: 題名の頭文字2字(例 Steel & Metalworking → `SM`)を区分の色の上に表示(診断で間違えた語 = 赤で target アイコン、文脈 = 紫、学術語彙 = 青、分野 = 青緑、基礎 = 緑)。色は 6.5 のテーマ色から取る。
  - 正誤は色だけでなくアイコンと文字でも示す(9章)。
  - データ(`components.json`、`vocab_packs.json`)は `icon` を持たない。
  - アプリのアイコン: 緑(`#58cc02`)の地に白い本(menu_book)。アダプティブアイコンとテーマアイコン(モノクロ)に対応する。ヘッダーにも同じ図柄の小さな目印を置く。
  - アバターは自作のシルエット(6.5)。
- レッスン画面: 上に進捗バーとハート、中央に問題、下に「確認」→正誤表示→「次へ」。

### 6.2 Word Components
- 6レベル。レベルLを開くには、L=1 か、レベルL-1のチェックポイントに合格済み。
- 単元をタップすると12問のレッスン。単元の達成は最大5回(5つの点)、5回で王冠。
- レッスン: 単元の全要素をシャッフルして2周分作り、先頭12問を使う。ハートは5。
- 問題の種類(6種からランダム):
  0. 要素 → 意味
  1. 意味 → 要素
  2. 語の穴埋め(要素部分を空欄にし、語の意味を併記)→ 要素
  3. 語 → 意味
  4. 意味 → 語
  5. 「この意味の要素を含む語は?」→ 語
- 選択肢は4つ。誤答候補は、同じ種類(prefix/root/suffix)・同じレベルの他要素から選び、正解と意味の先頭3文字が同じものは除く。
- 誤答したらハートが1つ減る。通常レッスンでは、誤答した問題を1回だけ末尾に再出題する。ハートが0になると失敗画面。
- 正誤表示のカードに、要素と意味、例語と意味を表示する。
- チェックポイント: そのレベルの全要素から20問、ハート4、再出題なし。合格するとそのレベルまでのチェックポイントが合格扱い(飛び級)。
- 用語集: 全要素の一覧。単元ごとのセクション目次と、戻るボタン付き。
- 復習: 期限の来た要素(`el:` のキー)を最大12問。ホームに「Component Review」を表示する。

### 6.3 Vocabulary Lab
**診断(アプリの外。ブラウザで受ける)**
- 診断は Android アプリには入れない。`python tools/build_diagnostic.py` が語の JSON から**1枚の HTML**(外部ファイルや通信なしで動く)を生成し、ブラウザで開いて受ける。生成物は `build/` に出し、コミットしない。
- 診断は2段階。出題はブラウザ側でランダムに選ぶ。前回の受験で出た語を避ける仕組みは作らない。
- **1段階目(200問)**: 各分野8問(易3・中3・難2)。既存の語と新しい語は区別せず、分野のプール32語から選ぶ。分野の順は混ぜて出す。
- **強弱の判定(相対評価)**: 1段階目の正解数(0〜8)で25分野に順位を付ける。同点なら「わからない」が多いほうを下にし、それも同じなら分野の表の順。下位8分野 = `weak`、中位9分野 = `normal`、上位8分野 = `strong`。
- **2段階目(最大264問)**: 1段階目で出なかった語(各分野24語)から出す。`weak` は24語すべて、`normal` は8語(易3・中3・難2)、`strong` は出さない。1段階目の点が低い分野から順に、分野ごとにまとめて出す(分野の中は易 → 難)。
- いつでも「ここで終える」を押すと、その時点までの結果の文字列を出せる(1段階目の途中でも可。その場合は強弱の判定をしない)。途中経過はブラウザに保存し、閉じても続きから再開できる。
- 1問: 見出し語を表示し、4つの定義から選ぶ(「I don't know」ボタン付き)。回答中は正誤を表示しない。
- 誤答候補: 同じ分野で同じ品詞(`pos`)の語を優先し、足りなければ他分野の同じ品詞から。
- 各段階の後と終了時(HTML 内): 総得点、分野ごとの棒グラフと強弱、誤答と未回答の見直し、**結果の文字列**のコピー。
- 結果の文字列: `LQD2.` + base64(UTF-8 の JSON)。2つの段階の回答を1つにまとめる。
  ```
  { "v": 2, "sessionId": "<ランダムな文字列>", "takenAt": "<ISO 8601>", "finished": true|false,
    "domainLevels": { "anthropology": "weak", ... },      // 1段階目を終えていなければ {}
    "answers": [ ["wd_kinship", 1, "c"], ["wd_taboo", 1, "u"], ["wd_clan", 2, "wd_totem"] ] }
                 // [wordId, 段階, 回答(c / u / 選んだ誤答の wordId)]
  ```
- アプリでの取り込み: Vocabulary Lab の「診断結果を取り込む」に文字列を貼る。形式を検査し、`DiagnosticResult` に保存する(同じ sessionId は回答の多いほうで置き換える)。間違えた語・わからなかった語は単語帳に入れる。アプリには分野ごとの得点と強弱の要約を表示する。
- 新アプリで取り込んだ結果がまだないときは、Web版から引き継いだ診断結果(8.3)を使う。

**パック**
- 並び順: ①最新の診断結果で間違えた語のパック(分野に4語以上間違いがあれば分野別、それ以外は「Scattered misses」にまとめる。1段階目の正解数が低い分野から。Web版から引き継いだ結果では、その分野の正解数の順)、②文脈パック、③「学術語彙」系、④分野パック、⑤基礎パック。診断で `weak` と判定された分野(Web版の結果では正答率3分の1以下)には印を付ける。
- レッスン: 6語を学習(カード表示)→ クイズ。クイズは各語を2回(シャッフル)。文脈パックは各項目1回。
- 問題の種類: ①語 → 意味、②定義 → 語、③例文の穴埋め(例文がある語のみ)、文脈パックは「最も近い言い換え」。
- クイズで初めて出会った語は復習に登録し、単語帳にも入れる。

**単語帳**
- 取り込んだ診断結果で間違えた語・わからなかった語を自動で追加。手動追加(語、意味、例文。例文には対象語を含める)も可能。
- 一覧は期限の近い順(`ReviewItem` の dueDay。復習に未登録・stage 5 の語は後ろ)に最大60件、各語の習熟度の点(5段階 = stage)を表示。

**復習**
- 期限が来た語(`wd:`)を最大12問、日付順に出題。

### 6.4 間隔反復(Web版の `expose` / `revDone` / `dueList` と同一の挙動)
- 間隔日数の配列 `OFFSETS = [1, 2, 4, 7, 12]`。
- 登録(expose): そのキーが未登録、または stage が5以上なら、`exposedDay = 今日`、`stage = 0`、`dueDay = 今日 + 1` で登録する。stage が5未満で登録済みなら何もしない。
- 復習で正解(revDone): stage が5以上なら何もしない。そうでなければ、現在の stage を c として stage を1増やし、新しい stage が5未満なら `dueDay = max(exposedDay + OFFSETS[stage], 今日 + OFFSETS[stage] - OFFSETS[c])`。stage が5になったら復習対象から外す。
- 期限リスト(dueList): 種別(`el`/`wd`)で絞り、stage が5未満かつ `dueDay <= 今日` を、期限の早い順、同じなら stage の小さい順に並べる。
- 復習の誤答では stage を戻さない(進めもしない)。
  - 注: Web版の `check()` は、復習中は正誤に関係なく `revDone` を呼ぶので、誤答でも stage が進む。新アプリは本節のとおり正解のときだけ進める(Web版との意図的な違い)。
- 通常レッスン・チェックポイントでは、正誤に関係なく各問の要素を登録(expose)する。再出題の問題では何もしない(Web版と同じ)。

### 6.5 Rewards
**XP**: 通常レッスン完了で `10 + 残りハート × 2`、チェックポイント合格で30。

**連続日数**(レッスン完了時に判定)
- 今日が最終活動日と違う場合のみ処理する。前回からの経過日数 g(初回は 9 とみなす)。
- g = 1 なら +1。g = 2 かつ 凍結(freeze)が残っていれば凍結を1つ消費して +1。それ以外は 1 にリセット。
- 最高記録(best)を更新する。表示用の連続日数は、g ≤ 1 または(g = 2 かつ凍結あり)のときのみ現在値、それ以外は 0。
- 凍結は最大2つ。最高記録が 7、30、100 に達したときに1つずつ付与する(同じ閾値で二重に付与しない)。

**ランク(XP)**: 0 Novice / 100 Apprentice / 300 Scholar / 700 Etymologist / 1500 Philologist / 3000 Lexicographer / 6000 Polymath。

**報酬(解放条件)**
| 条件 | 内容 |
|---|---|
| XP 0 | Whale(初期アバター) |
| XP 50 / 300 / 1000 / 2500 / 6000 | テーマ: Ocean / Violet / Sunset / Rose / Gold |
| XP 150 / 600 / 1500 / 4000 | アバター: Dolphin / Owl / Fox / Dragon |
| 最高連続日数 3 / 21 | テーマ: Teal / Midnight |
| 最高連続日数 14 / 60 | アバター: Eagle / Butterfly |
| 最高連続日数 7 / 30 / 100 | 連続日数の凍結 |

**テーマの色(主色/濃色)**: meadow `#58cc02/#58a700`、ocean `#1cb0f6/#1899d6`、violet `#ce82ff/#a568cc`、sunset `#ff9600/#cc7a00`、rose `#ff4b8b/#cc3c6f`、gold `#e5b800/#b38f00`、teal `#00c2a8/#009c88`、midnight `#6c7bff/#4f5ccc`。
- テーマはアプリの主色(主なボタン、進捗バー、見出しの色)を変える。正誤の色(緑・赤)と、単元・パックの区分の色(6.1)は変えない。

**アバター**
- 7種(whale / dolphin / owl / fox / dragon / eagle / butterfly)。絵文字は使わず、同じ線の太さ・単色で描いた自作のシルエット(`designsystem` のベクター画像 `res/drawable/avatar_*.xml`)。テーマの主色の丸の上に白で表示する。
- ヘッダーにアバターを表示し、タップで Rewards 画面を開く(6.1)。

**Rewards 画面**
- 上部: アバター、ランク、XP と次のランクまでの残り、連続日数(表示用、6.5)、最高記録、残りの凍結数。
- 報酬の一覧: 上の表の順に、解放済み / 未解放(条件と残り)を表示する。
- テーマとアバターは、解放済みのものから選べる。選んだものは `UserStats` の theme / avatar に保存する。

---

## 7. 発音モジュール(`:pronunciation`、独立)

### 7.0 目標の水準
- 音素単位の採点と弱点練習の細かさを、BoldVoice と同程度にする。
- 抑揚・強勢(プロソディ)の評価は対象外(7.2。追加課金のため)。
- BoldVoice の教材・文面・画面は写さない(目標とする水準の目安としてだけ使う)。

### 7.1 独立性
- 他の機能のデータ・画面・DBを共有しない。XP・連続日数・復習とも連携しない。
- 専用の Room データベース(別ファイル)を持つ。ホーム画面に入口のカードを置くだけで、モジュール自体は単体で起動できる。

### 7.2 評価の設定(Azure Pronunciation Assessment)
- ロケール: `en-US`。リファレンステキストを渡して採点する。
- 粒度: Phoneme。音素表記は IPA。`NBestPhonemeCount` を指定し、混同先の候補も取得する。
- ミスキュー(読み飛ばし・挿入)の検出を有効にする。
- プロソディ評価は使わない(追加課金対象のため)。
- 練習文(約70語)は連続認識(`startContinuousRecognitionAsync`)で、区間ごとの結果を集約する。単語練習は単発認識でよい。
- 無料枠(F0)のリソースだけを使い、S0への切り替えはしない。
- 音声は端末に保存しない(Azureへ送信のみ)。必要になれば別途仕様を追加する。
- 録音はまず端末のメモリに取り(16 kHz、16 bit、モノラル。ファイルには書かない)、端末内で声のある区間を判定して、前後の無音を切ってから Azure に送る(7.2.2)。
- 録音時間(秒)を記録し、月の合計を18,000秒(5時間)に対する割合で表示する。80%で警告、100%で採点を停止する。
  - 録音時間は、Azure へ実際に送った音声の長さ(無音を切った後)。採点できなかった録音も、Azure へ音声を送っていれば数える。声が見つからず送らなかった録音は数えない。
  - 「月」は Azure の請求の区切り日で区切る。区切り日(1〜28、既定 1)は発音画面で設定できる。期間は「直近の区切り日(その日を含む)から次の区切り日の前日まで」。日付は端末のローカル日付。

### 7.2.1 保存(発音専用の Room、`pronunciation.db`)
- `Attempt`: id、at(エポックミリ秒)、referenceText、kind(`word` / `passage` / `drill`)、recordedSec、scored(採点できたか)、pronScore、accuracy
- `PhonemeResult`: attemptId、word(参照テキスト中の語、小文字)、index(語の中の位置、0始まり)、azure(Azure の記号)、arpabet(7.3 の対応。表にない記号なら空)、accuracy、heard(N-best の1位が期待の音素と違うときのその記号。同じなら空)、at
- `PronSetting`: key、value(区切り日など)
- `PracticeItem`(DB 版2で追加): word(主キー、小文字)、arpabet(対象の音素)、passes(合格回数)、state(`learning` / `check7` / `check30` / `done`)、dueAt(再確認の期限。エポックミリ秒。練習中は 0)、updatedAt
- 他のDBとは共有しない。バックアップ(8.4)の対象外(必要になれば別途仕様を追加する)。

### 7.2.2 無音の切り取り(端末内)
- 20 ミリ秒ごとに音の大きさ(RMS)を測る。最初の 100 ミリ秒で周りの雑音の大きさを測り、その 3 倍(下限あり)を超える区間を「声」とする。
- 声が 60 ミリ秒続いたら話し始めとみなす。話し始めてから 0.8 秒無音が続いたら録音を自動で止める(単語練習)。
- 送るのは「話し始めの 0.24 秒前から、最後の声の 0.24 秒後まで」。語頭・語末の弱い子音(s、f、th など)を切らないための余白。
- 6 秒たっても声がなければ止め、何も送らない。1 回の録音は最長 15 秒。
- 練習文(連続認識):
  - 「Stop」ボタンで止める。押さなくても、話し始めてから 3 秒の無音で自動で止める。1 回の録音は最長 60 秒。
  - 前後の無音を切るのは単語と同じ。加えて、途中の 0.6 秒を超える無音は 0.3 秒に縮めてから送る(息継ぎの分を節約)。
  - 区間ごとの結果の語を集め、参照テキストの語と順に照らし合わせ(最長共通部分列。大文字小文字と記号は無視)、対応しない参照の語を読み飛ばし(Omission、0 点)、対応しない認識の語を挿入(Insertion)とする。Azure が区間ごとに付ける Omission は使わない。
  - Azure の全体の点(Accuracy など)は、区間の点を語数で重み付けした平均。

### 7.3 音素の表記対応
CMUdict(ARPAbet)と Azure の IPA 出力を対応づける表を `tools/` と `pronunciation/` に持つ。

実機で確認した Azure の出力(2026-12-02、"very" と "world"): R は `ɹ`、IY は `i`、ER(強勢あり)は `ɝ`。
- 照合は「Azure の記号 → ARPAbet の基本記号(強勢の数字を除く)」で行う。表示用の IPA(5.7、R を `r` と書く)とは別に持つ。
- 1つの ARPAbet に複数の記号が来うるものは、どれも同じ音素として扱う: AH ← `ʌ` `ə`、ER ← `ɝ` `ɚ` `ɜ`、R ← `ɹ` `r`、G ← `ɡ` `g`。長音記号 `ː` は無視する。
- 表にない記号が来たら、その音素は記録せず、画面にそのまま表示する(未対応として後で表に足す)。

| ARPAbet | IPA | ARPAbet | IPA | ARPAbet | IPA |
|---|---|---|---|---|---|
| AA | ɑ | AE | æ | AH | ʌ / ə |
| AO | ɔ | AW | aʊ | AY | aɪ |
| B | b | CH | tʃ | D | d |
| DH | ð | EH | ɛ | ER | ɝ / ɚ |
| EY | eɪ | F | f | G | ɡ |
| HH | h | IH | ɪ | IY | i |
| JH | dʒ | K | k | L | l |
| M | m | N | n | NG | ŋ |
| OW | oʊ | OY | ɔɪ | P | p |
| R | ɹ | S | s | SH | ʃ |
| T | t | TH | θ | UH | ʊ |
| UW | u | V | v | W | w |
| Y | j | Z | z | ZH | ʒ |

### 7.4 画面
発音モジュールを開くと文章練習が出る(単語を自由に入力する練習は置かない)。戻る操作は 音素練習 → 弱点一覧 → 文章練習 → モジュールを閉じる の順。
1. **文章練習**(最初の画面): 練習文を表示 → 録音 → 結果。結果は、単語ごとの色分け(スコア)、低スコアの音素の強調、期待の音素と聞こえた音素(N-best)の一覧、ミスキュー。練習するものがあるとき(弱点の音素か、期限の来た再確認があるとき)だけ「Practice weak sounds」ボタンを出す。
2. **弱点一覧**(Practice で開く): 弱点の音素(7.5)だけを、悪い順に、直近の平均と推移、聞こえた別の音、最近の誤り例とともに出す。音素を押すと練習する音を選べる。「Start practice」で音素練習へ。
3. **音素練習**: 選んだ音素を含む単語を出題し、7.5 に従って習得を判定する。
   - 録音が終わると、すぐに自分の録音(無音を切った後のもの)を再生する。再生と並行して採点し、再生と採点の両方が終わってから結果を出す。
   - 結果の画面に、語の発音記号と2つのボタンを置く: 「My voice」(自分の録音をもう一度再生)と「Model」(お手本。端末の読み上げ機能 TextToSpeech、en-US)。一方を再生し始めたら、もう一方は止める。
   - 自分の録音はメモリにだけ持ち、次の語に進むか練習を離れたら捨てる(ファイルには書かない)。

### 7.5 弱点と習得の判定
- 厳しい点(アプリ側で計算。Azure の点は甘めに出るため):
  - 音素: Azure の AccuracyScore。ただし N-best の1位が期待の音素と違えば(7.3 の ARPAbet で比べる。表にない記号は記号のまま比べる)、上限 60 点(設定値 `mismatchCap = 60`)。N-best がなければそのまま。
  - 語: その語の音素の厳しい点の最低値。音素のない語(読み飛ばし)は Azure の語の点。
  - 全体: 参照テキストの語(挿入を除く)の厳しい点の平均。
  - 画面は厳しい点を主に表示し、Azure の元の点を小さく添える。弱点・習得の判定(この節)はすべて厳しい点で行う。
- 記録: 文章練習・単語練習のたびに、音素ごとのスコア、語、日時を保存する。
- 弱点: 各音素の直近10回の厳しい点の平均が90未満(設定値)のものを弱点とする。
- 出題: 弱点の音素を含む語を CMUdict(同梱の一部)から選ぶ。同じ音素でも位置(語頭・語中・語末)を変えて出す。混同先がある場合は、対になる語(最小対立)も出題する。
- 習得(クリア)条件: 練習対象の**その間違えた単語**で、語の厳しい点が **90点以上を通算2回**(連続を要求しない。設定値 `requiredPasses = 2`、`consecutive = false`)。
- 習得後: 7日後と30日後に再確認し、90点未満なら弱点に戻す。
- 段階: 単語単体 → 短い句 → 練習文(7.4-1)で確認。(現在は単語単体のみ。短い句は未実装)

### 7.5.1 音素練習の出題(7.4-3)
- 出題する語の一覧 `pronunciation/src/main/assets/practice_words.json` は `tools/build_practice_words.py` が作る。元は、Vocabulary Lab の見出し語、Word Components の例語、練習文の語、`tools/practice_extra_words.txt`(最小対立のための日常語。手書き)。1語で、英字だけで、CMUdict にあるものに限る。各語の音素(ARPAbet、強勢の数字なし)を持つ。発音モジュールの独立(7.1)のため、他のモジュールの assets を実行時には読まない。
- 紛らわしい音の組(日本語話者向け、手書き): IH–IY、R–L、TH–S、DH–Z、V–B、F–HH、AE–AH、AE–EH、UH–UW、ER–AA、SH–S、OW–AO。最小対立(1つの音素だけが違う語の組)は、この組について一覧の中から tools が探して `practice_words.json` に入れる。
- 1回分(セット)の作り方: 対象の音素は弱点のうち最も点の低いもの(画面で他の弱点に切り替えられる)。並びは、① 再確認の期限が来た語(音素を問わず、3語まで) → ② 対象の音素の練習中の語(3語まで) → ③ 対象の音素を語頭・語中・語末に含む語を1語ずつ(未出題のものから無作為) → ④ 最小対立の組1つ(よく聞き間違える相手の音との組を優先)。重複を除いて最大8語。
- 練習中の語(その間違えた単語): 音素練習で語の厳しい点が90未満だった語と、弱点一覧の「最近の誤り」の語。厳しい点90以上で1回の合格。通算2回で習得とし、7日後に再確認、合格なら30日後に再確認、合格で完了。再確認で90未満なら練習中に戻し、合格回数を0にする。
- 音素練習の採点も Attempt(kind `drill`)と PhonemeResult に保存する(弱点の計算と録音時間に含む)。

### 7.6 練習文の選び方
- 弱点の音素(7.5)を多く含む練習文を優先して出す(`phonemeCoverage` の弱点の音素の合計が多い順)。同じなら採点回数の少ないものを、それも同じならファイルの順に。
- 同じ文を連続で出さない。

### 7.7 エラー処理
- ネットワークなし/認証エラー/無料枠超過: 採点せず、理由を表示する。録音は破棄する。
- マイク権限が拒否された場合は、設定画面への案内を出す。

---

## 8. バックアップとデータ引き継ぎ

### 8.1 Web版のデータ
Web版は `localStorage` の2つのキーに保存している(`legacy/index.html` と実際のバックアップで確認済み)。

**`lq`(変数 `S`)**
```
{ xp, streak, last, done{ "<単元番号>": 回数 }, cp{ "<レベル番号>": 1 },
  wb{ "<語>": { d, e, box, due } }, pk{ "<パックID>-<レッスン番号>": 1 },
  sr{ "<キー>": { t, n, due } }, fr, fg["st7", ...], best, theme, av, mig, nb{...} }
```
| フィールド | 型 | 意味 |
|---|---|---|
| `xp` | 整数 | 累計XP(Number Listening で得たXPも含む) |
| `streak` / `best` | 整数 | 連続日数 / 最高記録 |
| `last` | 文字列 | 最終活動日。JS の `Date.toDateString()`(例 `"Tue Dec 01 2026"`)、端末のローカル日付。未活動なら `""` |
| `done` | `{ "<単元番号>": 1〜5 }` | 単元の達成回数。単元番号は Web版 `RAW` の配列添字(0〜21)で、レベル順ではない |
| `cp` | `{ "<レベル番号>": 1 }` | チェックポイント合格。レベル番号は 0 始まり(`CURR` の添字。0 = Level 1) |
| `wb` | `{ "<語>": {...} }` | 単語帳。キーは小文字の見出し語(句を含む。例 `take issue with`) |
| `wb.*.d` | 文字列 | 意味 |
| `wb.*.e` | 文字列 / `null` | 例文。対象語は `[...]` で囲む。なしは `null` |
| `wb.*.box`, `wb.*.due` | 整数 | 旧ライトナー方式の箱(0〜5)と期限(ミリ秒、未設定は 0)。更新する関数 `wbUp` は呼ばれておらず、**現行版では書き込まれない残骸**。`due` は単語帳一覧の並び順にだけ使われている |
| `pk` | `{ "<パックID>-<レッスン番号>": 1 }` | パックのレッスン完了。レッスン番号は 0 始まり。パックIDに `-` を含むもの(`ielts-context`)があるので、最後の `-` で分ける |
| `sr` | `{ "<キー>": { t, n, due } }` | 復習状態。`t` = 登録日、`n` = stage(0〜5)、`due` = 期限。`t`/`due` は日数(下記 `dn()`) |
| `fr` | 整数 | 残りの凍結数(0〜2) |
| `fg` | 文字列の配列 | 付与済みの凍結(`"st7"`、`"st30"`、`"st100"`) |
| `theme` | 文字列 | `meadow` / `ocean` / `violet` / `sunset` / `rose` / `gold` / `teal` / `midnight` |
| `av` | 文字列 | アバターの**絵文字そのもの**(🐋 🐬 🦉 🦊 🐉 🦅 🦋) |
| `mig` | 整数 | Web版内部の移行済みフラグ。引き継がない |
| `nb` | `{ "<難度>": 最高点 }` | Number Listening の最高点(非目標。1.2) |

- 初期値: `{xp:0, streak:0, last:'', done:{}, cp:{}, wb:{}, pk:{}, sr:{}, fr:0, fg:[], best:0, theme:'meadow', av:'🐋'}`。古いデータでは欠けているフィールドがありうる。
- 日数 `dn()` = `floor((UTCミリ秒 − タイムゾーンオフセット) / 86400000)`、すなわちローカル日付のエポックからの日数。5.5 の日付表現と同じ。
- `sr` のキー:
  - `e:<単元番号>:<要素表記>` — 要素の復習。要素表記は Web版 `RAW` の1列目そのもの(例 `ab-/abs-`、`-ance/-ence`。`/` 区切りの複数形を含む)。
  - `v:<語>` — 語の復習。`<語>` は `wb` のキーと同じ小文字の見出し語。
- パックIDは、基礎 `0`〜`3`、分野 `e0`〜`e6`、学術語彙 `g0`〜`g4`、`ielts-context`、診断由来 `m<分野番号>` と `mx`。

**`lqd2`(変数 `D`)**
```
{ a: [ "c" | "u" | "<選んだ定義の文字列>", ... ] }
```
- 診断300問の回答。添字 i は `DQ[i]`(= `RQ[i]`。`DATA` の分野順・行順で、シャッフルされない)に対応するので、添字から語と分野を一意に引ける。
- `"c"` = 正解、`"u"` = I don't know、それ以外 = 選んだ誤答の定義文。途中なら長さは300未満。

### 8.2 Web版のバックアップ機能(`bak` 画面)
- 書き出し(`bakExport`): `"LQ1." + base64(UTF-8(JSON.stringify({ s: S, d: D })))`。つまり8.1の `lq` が `s`、`lqd2` が `d` に入った1つの文字列。改行なし。
- 画面ではテキストとして表示し、クリップボードにコピーするだけで、ファイルは作らない。利用者がテキストファイルに貼って保存したものを「バックアップファイル」とする(末尾に改行や空白が付きうる)。
- 読み込み(`bakGo`): 前後の空白を除き、`LQ1.` で始まること、base64 → UTF-8 → JSON で読めること、`s.xp` が数値であることを確認する。満たさなければ無効。確認後、`S` に `s` を上書き(`Object.assign`)し、`d.a` があれば `D` を置き換える。
- 新アプリのインポートも同じ検査を行う(前後の空白は除く。`LQ1.` 以外の接頭辞は拒否)。
- テスト用サンプルは `tools/fixtures/` に置く(実データから作り変えた架空の値。実データ `private/` はコミットしない)。

### 8.3 インポートの要件
- Web版のバックアップファイルを読み込み、新アプリの状態に変換する。
- 引き継ぐもの: XP、連続日数と最高記録、最終活動日、凍結、凍結付与の履歴、テーマ、アバター、チェックポイントの合格、単語帳、診断の回答、復習状態。
- 入力: `LQ1.` コードのテキスト貼り付けと、それを保存した `.txt` ファイルの選択の両方に対応する。検査は 8.2 と同じ。
- 引き継がないもの: `nb`(Number Listening)、`mig`、`wb` の `box` と `due`(Web版でも更新されていない残骸。8.1)。XP は Number Listening 由来の分も含めてそのまま引き継ぐ。
- 変換ルール:
  - `xp`、`streak`、`best`、`fr`、`fg`、`theme` はそのまま。`last`(`toDateString` 形式)はローカル日付として解釈し、エポックからの日数にする(空なら未活動)。
  - `av`(絵文字)はアバターIDに変換する: 🐋 `whale`、🐬 `dolphin`、🦉 `owl`、🦊 `fox`、🐉 `dragon`、🦅 `eagle`、🦋 `butterfly`。不明なら `whale`。
  - `cp` の旧レベル番号 i(0始まり)は新レベル i+1 の合格とする。
  - `sr` の `e:<単元番号>:<要素表記>` は、要素表記から新しい要素IDを引いて `el:<elementId>` に変換する(表記と要素IDの対応表はデータ変換時に `tools/` が作る)。
  - `sr` の `v:<語>` は、語の綴りから語IDを引いて `wd:<wordId>` に変換する。データにない語(手動追加語)は `uw_` のIDを付けて `wd:uw_…` にする。
  - `t` → exposedDay、`n` → stage、`due` → dueDay。
  - 複数の旧キーが同じ新キーになったとき(重複要素の統合など)は、stage の高いほうを残し、同じなら dueDay の早いほうを残す。
  - 新IDに対応づけられない `e:` / `v:` は `LegacyUnmapped` に原文のまま保存し、インポート結果に一覧で出す。
  - `wb` は語IDを引いて `WordBank` に入れる(なければ `uw_`)。意味 `d` と例文 `e` はバックアップの値を使う。
  - `done`(単元の点): 単元は Web版の22単元をそのまま使っている(5.2)ので、旧単元番号から新しい単元へ直接対応づける(`components.json` の単元が `legacyIndex` を持つ)。既に点がある場合は大きいほう。
  - `pk`(パックのレッスン完了): パックの `legacyIds` と同じレッスン番号で対応づける(語の並びと6語区切りが同じため)。診断から作るパック(`m<分野番号>`、`mx`)は毎回作り直すものなので引き継がない。
  - 将来、単元やパックを組み替えた場合は、この直接の対応をやめ、復習状態から再計算する(5.6)。
  - 診断の回答(`lqd2`)は、添字から語(8.1)を引き、新しい語IDに対応づけて `source = legacy` の `DiagnosticResult` として保存する。途中の回答も保存する。
  - Web版のつづりで語を引くときは、見出し語に加えて `legacyHeadwords`(5.3)も使う。
- インポートは冪等にする。何度実行しても、状態が壊れたり二重加算されたりしない。
  - `UserStats`(XP、連続日数、最高記録、最終活動日、凍結、凍結付与の履歴、テーマ、アバター)は Web版の値で置き換える(加算しない)。
  - 復習状態は統合する(同じキーは stage の高いほう、同じなら dueDay の早いほう)。チェックポイント・パックのレッスン完了は和集合。単元の点は大きいほう。単語帳は無い語だけ追加。`LegacyUnmapped` はキーで上書き。診断は sessionId `legacy` で上書き。
- 実行前に、現在の状態を 8.4 の形式でアプリ内(`files/backups/auto-<日時>.json`)に自動バックアップする。自動バックアップは新しい5件だけ残す。
- インポート結果の画面に、引き継いだ件数(復習・単語帳・単元・チェックポイント・パック)、対応づけられなかった項目の一覧、連続日数の注意を表示する。
- 連続日数は最終活動日に依存する(6.5)。インポート直後は、最終活動日からの経過日数で連続が途切れる場合がある。インポート時に、その旨を画面に表示する。

### 8.4 新アプリのバックアップ
- 書き出し: 全状態を1つの JSON で、利用者が選んだ場所(Android の「ファイルを作成」画面。Google ドライブや端末内など)に保存する。ファイル名は `lexicon-quest-backup-<日付>.json`。
  ```
  { "format": "lexicon-quest-android", "version": 1, "exportedAt": "<ISO 8601>",
    "userStats": {...}, "unitProgress": [...], "levelCheckpoints": [...], "packLessons": [...],
    "reviewItems": [...], "wordBank": [...], "diagnosticResults": [...], "legacyUnmapped": [...] }
  ```
- 読み込み: 同じ形式を、ファイル選択か貼り付けで読み込む。`version` がアプリの対応より新しければ拒否する。読み込みは「復元」で、現在の状態を全部置き換える(実行前に自動バックアップ。8.3 と同じ)。
- 画面: Rewards とは別に「Backup & transfer」画面を置く(ホームから開く)。Web版のコード(`LQ1.`)と新アプリのバックアップ(`{` で始まる JSON)は、内容の先頭で判別して同じ入口から読み込む。

### 8.5 Web版からの切り替え
- Web版は、Android版が使えるようになるまで使い続ける。
- 引き継ぎ用のバックアップは、切り替えの直前に Web版で書き出し直す(開発中に `private/` に置いたものは形式確認用で、引き継ぎには使わない)。

---

## 9. 非機能要件
- オフライン: 発音と語の写真(5.8)以外はネットワーク不要。IPA、語の分解、図もアプリ内のデータだけで表示する。
- 起動: コールドスタートでホーム表示まで2秒程度(目安)。JSONの読み込みは起動時に非同期で行う。
- 保存: レッスン完了ごとに保存する。強制終了で進捗を失わない。
- アクセシビリティ: 文字の拡大に追従する。色だけに頼らず、正誤にアイコンも併記する。
- プライバシー: Azure へ送るのは発音練習の音声のみ。保存はしない。写真の表示では、語の写真の題名(`topic`)が Wikipedia に、固定の画像の URL がその配信元(NASA など)に送られる。進捗などの利用者のデータは送らない。
- 保存場所: 進捗は端末内の DB、自動バックアップは端末内の `files/backups/`。キャッシュ用のフォルダには何も置かない。Android の自動バックアップは無効(`allowBackup=false`)なので、データを守る手段は Backup & transfer のファイル保存(8.4)。
- ライセンス表示: アプリ内に、同梱したデータ・素材(CMUdict、Material Symbols)の著作権表示とライセンス文を表示する画面を置く。ライセンス文はビルド時に `third_party/` から assets にコピーする(二重に持たない)。

---

## 10. テスト
- `core` の単体テスト(必須): 間隔反復(6.4の例を網羅)、連続日数(境界: 1日/2日/凍結あり・なし)、XP計算、出題生成(誤答候補の条件)、インポート変換。
- `tools/` の検査スクリプトが、データ追加のたびに通ること(ID重複、診断プールの分野・難易度の配分、IPA の欠落、練習文の音素網羅)。
- 実機での手動確認: マイク権限、録音、Azure 採点の往復、通知なし。

---

## 11. マイルストーン
1. リポジトリと環境、データの JSON 変換(`tools/` で `legacy/index.html` から取り出す。Word Components の分。語彙は難易度や診断セットを新たに決める必要があるため、3 で行う)
2. Word Components(重なりの整理を含む)
3. Vocabulary Lab。次の順に進める: a. 既存495語の JSON 変換(品詞・難易度・分野・IPA・分解を付ける)と、既存の診断300語の例文 → b. 画面と診断HTML → c. 診断の新しい語500語(5分野ずつ5回に分ける)
4. Rewards と、バックアップのインポート/エクスポート
5. 発音モジュール(まず単体で実機確認し、その後に練習文・弱点・音素練習)

各段階の終わりに、ビルドとテストが通ることを確認してからコミットする。

---

## 12. 未確定事項
- ラテン語根の頻度順のレベル再配置と、単元名の I/II/III の廃止(5.2)
- Azure が強勢のない ER に `ɚ` を返すか(7.3。どちらでも ER として扱うので動作には影響しない)
- 弱点の閾値(90)と習得判定の仕様(通算か連続か。現在は通算2回)
- 練習文の本数(最初は10本程度から)
- 学習用パックと文脈問題の増量の要否(5.3。M3 では行わない)
- 診断の強弱判定の境界(下位8 / 中位9 / 上位8)と2段階目の出題数は、使ってみて調整する
