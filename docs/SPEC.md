# Lexicon Quest Android 仕様書

版: 1.0(初版) / 対象: 個人利用の英語学習アプリ(Android)

この文書は、Claude Code が実装の根拠とする唯一の仕様である。矛盾や不明点があれば実装前に質問し、勝手に補わない。決定事項の変更はこの文書を先に更新する。

---

## 1. 目的と範囲

### 1.1 目的
Web版 Lexicon Quest(`legacy/index.html`、単一HTML、約1,660行)の次の3機能を Kotlin のネイティブ Android アプリとして作り直し、独立した発音練習モジュールを新規に加える。

1. Word Components(接頭辞・語根・接尾辞の学習)
2. Vocabulary Lab(診断テスト、語彙パック、単語帳、復習)
3. Rewards(XP、連続日数、ランク、テーマ、アバター)
4. 発音モジュール(新規。Azure Pronunciation Assessment による音素単位の採点と弱点練習)

### 1.2 非目標
- Number Listening、Library は移植しない(Web版の `num`、`lib` 画面)。
- Google Play での公開、アカウント機能、クラウド同期、広告、課金は扱わない。
- 日本人学習者に特化した誤り分類は行わない(汎用の音素評価のみ)。

### 1.3 前提
- 利用者は1人(開発者本人)。1日の利用はアプリを開いて約30分、発話は正味で数分。
- 発音以外はすべて端末内で完結し、オフラインで動く。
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
| 最低 SDK | 26 を既定とする。Azure Speech SDK の要件を公式ドキュメントで確認し、必要なら引き上げる |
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
├─ tools/                     # データ変換・検証スクリプト(Python)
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
```
`app/build.gradle.kts` が読み取り、`BuildConfig` に渡す。キーをソース・ログ・コミットに出さない。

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
| 語彙 | `wd_<ascii小文字>`(同綴りの別語義は `wd_<語>_2`) | `wd_ductile` |
| ユーザー追加語(データにない語) | `uw_<ascii小文字>`(空白・記号は `_`。衝突したら `_2`, `_3`…) | `uw_zephyrine` |
| パック | `pk_<slug>` | `pk_steel` |
| 診断セット | `A` / `B` / `C` | |
| 練習文(発音) | `ps_<3桁>` | `ps_001` |

一度付けたIDは変更しない。削除した場合も欠番にする(再利用しない)。

### 5.2 Word Components(`components.json`)
```
{
  "schemaVersion": 1,
  "levels": [ { "level": 1, "name": "Beginner", "goal": "..." }, ... ],   // 6段階
  "units":  [ { "id": "un_1_pre_01", "level": 1, "kind": "p|r|s|o",
                "title": "...", "icon": "🌱", "elementIds": ["el_un", ...] } ],
  "elements": [ { "id": "el_anti", "forms": ["anti-", "ant-"], "meaning": "against; opposite",
                  "kind": "p|r|s", "origins": ["latin|greek|oe|other", ...],
                  "examples": [ { "word": "antibiotic", "bracket": "[anti]biotic",
                                  "gloss": "medicine against bacteria" } ] } ]
}
```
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

### 5.3 Vocabulary Lab(`vocab_words.json`、`vocab_packs.json`、`diagnostic.json`)

**語彙**
```
{ "id": "wd_ductile", "headword": "ductile", "pos": "adj",
  "definition": "able to be drawn out into thin wire",
  "example": "Copper is [ductile], so it is ideal for electrical wire.",
  "etymology": "Latin ducere (to lead)",        // 空可
  "domain": "engineering",                      // 5.3の分野ID(25分野)
  "difficulty": 1|2|3,                          // 易・中・難
  "diagnosticSet": "A"|"B"|"C"|null }
```
- 定義・例文は自作する。辞書や他サイトの文面を転載しない。
- 例文中の `[...]` は対象語の位置を示す(穴埋め問題に使う)。

**分野(25)**: Anthropology, Archaeology, Chemistry, Geology, Space Science, Physics, Biology, Ecology & Environment, Medicine & Anatomy, Genetics & Evolution, Psychology, Linguistics, Sociology & Education, Economics & Finance, Politics & Law, Philosophy & Logic, Mathematics & Statistics, Computing & Technology, Engineering & Metallurgy, Architecture & Urban Planning, Meteorology & Climate, Oceanography & Geography, Agriculture & Food, Arts & Literature, History & Religion。

**パック**
```
{ "id": "pk_steel", "title": "Steel & Metalworking", "icon": "🏭",
  "group": "foundation|field|gap|phrase|context",
  "domain": "engineering" | null, "wordIds": ["wd_ore", ...] }
```
- 1レッスン = 6語。語の追加で区切りが変わっても、進捗は語単位の復習状態から計算する(5.6を参照)。
- 文脈パック(`context`)は後述の言い換え問題を使う。

**文脈問題(`context_items.json`)**
```
{ "id": "cx_001", "phrase": "bear on", "definition": "...", "note": "...",
  "sentence": "The soil samples [bear on] the debate...",
  "correct": "The samples are relevant to the debate.",
  "distractors": ["...", "...", "..."] }
```

**診断**
- 25分野 × 8語 = 200問を1セットとし、A / B / C の3セット(互いに重複しない)を用意する。診断対象は600語。
- 各セットは、分野ごとに難易度が易・中・難(おおよそ 3:3:2)になるよう選ぶ。
- 受ける回ごとに順に A → B → C を使う。同じセットは繰り返さない。

**増量目標**
- 診断対象の語: 現状300 → 600(A/B/C 各200)。
- 学習用のパック語: 現状約180項目+文脈問題18 → 約2倍(語約360、文脈問題約36)。
- 増量した語は `tools/validate_vocab.py` で、ID重複、同一見出し語の重複、定義の欠落、例文に `[...]` がないものを検査する。

### 5.4 練習文(`passages.json`)
```
{ "id": "ps_001", "title": "...", "text": "…約70語…", "wordCount": 68,
  "genre": "narrative|news|dialogue|explanation|procedure",
  "phonemeCoverage": { "TH": 5, "DH": 7, ... } }   // tools が生成する
```
- 約70語(65〜80語)。英語は米音を前提にし、語彙は一般的なものにする。
- `tools/check_passage_coverage.py` が CMUdict で音素出現数を数え、`phonemeCoverage` を生成する。39音素すべてが、全練習文の合計で十分に(各音素が少なくとも10回以上)出るようにする。

### 5.5 保存する状態(Room)
- `UserStats`: xp, streak, bestStreak, lastActiveDate, freezeCount, grantedFreezeKeys, theme, avatar
  - avatar は ID(`whale` / `dolphin` / `owl` / `fox` / `dragon` / `eagle` / `butterfly`)。
- `UnitProgress`: unitId, completions(0〜5)
- `LevelCheckpoint`: level, passed
- `PackLessonProgress`: packId, lessonIndex, done
- `ReviewItem`: key(`el:<elementId>` または `wd:<wordId>`。wordId は `wd_…` か `uw_…`)、exposedDay, stage(0〜5)、dueDay
- `WordBank`: wordId(`wd_…` か `uw_…`)、headword、definition、example。期限は持たない(並び順は `ReviewItem` の dueDay を使う。6.3)
- `DiagnosticResult`: setId(`A` / `B` / `C`、Web版から引き継いだものは `legacy`)、takenAt(引き継ぎ分は空)、answers(wordId → correct/unknown/選択した文字列)
- `LegacyUnmapped`: Web版から引き継いだが新IDに対応づけられなかった復習項目。originalKey(`e:…` / `v:…` の原文)、t、n、due。捨てずに保持し、一覧で確認できるようにする
- 日付は端末のローカル日付を整数の日数(エポックからの日数)で持つ。

### 5.6 進捗の再計算ルール
パックのレッスン完了や単元の「点」は保存値だけに頼らず、必要なときに復習状態から再計算できるようにする(語や単元の組み替えで保存値が合わなくなるのを避ける)。

---

## 6. 機能仕様(Web版の挙動に合わせる)

### 6.1 共通
- ホーム: モジュールのカード(Word Components / Vocabulary Lab / 発音練習 / Rewards)。ヘッダーに連続日数とXP、タップでRewardsへ。
- 見た目: Web版の配色を踏襲する(緑 `#58cc02`、青 `#1cb0f6`、黄 `#ffc800`、赤 `#ff4b4b`)。ライト/ダーク両対応。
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
**診断**
- 1問: 見出し語を表示し、4つの定義から選ぶ(「I don't know」ボタン付き)。回答中は正誤を表示しない。
- 誤答候補: 同じ分野で同じ語の型(形容詞風/動詞(`to ...`)/名詞)を優先し、足りなければ他分野から。
- 終了後の結果: 総得点、分野ごとの棒グラフ、誤答と未回答の見直し、結果のテキスト書き出し(コピー)。
- 同じセットを繰り返さない(5.3)。

**パック**
- 並び順: ①診断で間違えた語のパック(分野に4語以上間違いがあれば分野別、それ以外は「Scattered misses」にまとめる。点の低い分野から)、②文脈パック、③「学術語彙」系、④分野パック、⑤基礎パック。診断で正答率が低い分野(目安: 3分の1以下)には印を付ける。
- レッスン: 6語を学習(カード表示)→ クイズ。クイズは各語を2回(シャッフル)。文脈パックは各項目1回。
- 問題の種類: ①語 → 意味、②定義 → 語、③例文の穴埋め(例文がある語のみ)、文脈パックは「最も近い言い換え」。
- クイズで初めて出会った語は復習に登録し、単語帳にも入れる。

**単語帳**
- 診断で間違えた語を自動で追加。手動追加(語、意味、例文。例文には対象語を含める)も可能。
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
- 録音時間(秒)を記録し、月の合計を18,000秒(5時間)に対する割合で表示する。80%で警告、100%で採点を停止する。

### 7.3 音素の表記対応
CMUdict(ARPAbet)と Azure の IPA 出力を対応づける表を `tools/` と `pronunciation/` に持つ。初回の実機テストで Azure の実際の出力記号を確認し、表を確定する(例: `r` と `ɹ`、`ɝ` と `ɚ` の扱い)。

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
1. **文章練習**: 練習文を表示 → 録音 → 結果。結果は、単語ごとの色分け(スコア)、低スコアの音素の強調、期待の音素と聞こえた音素(N-best)の一覧、ミスキュー。
2. **弱点一覧**: 音素ごとの直近の平均スコアと推移、「よく間違える音素」のランキング、各音素の最近の誤り例。
3. **音素練習**: 弱点の音素を含む単語を出題し、7.5 に従って習得を判定する。

### 7.5 弱点と習得の判定
- 記録: 文章練習・単語練習のたびに、音素ごとのスコア、語、日時を保存する。
- 弱点: 各音素の直近10回の平均が75未満(設定値)のものを弱点とする。
- 出題: 弱点の音素を含む語を CMUdict(同梱の一部)から選ぶ。同じ音素でも位置(語頭・語中・語末)を変えて出す。混同先がある場合は、対になる語(最小対立)も出題する。
- 習得(クリア)条件: 練習対象の**その間違えた単語**で、語の正確性(AccuracyScore)が **90点以上を通算2回**(連続を要求しない。設定値 `requiredPasses = 2`、`consecutive = false`)。
- 習得後: 7日後と30日後に再確認し、90点未満なら弱点に戻す。
- 段階: 単語単体 → 短い句 → 練習文(7.4-1)で確認。

### 7.6 練習文の選び方
- 弱点の音素を多く含む練習文を優先して出す。なければ未使用のものを順に。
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
  - `done`(単元の点)とパックのレッスン完了は、旧い番号を新しい単元・パックに自動対応づけできないため、復習状態から再計算する。再計算できないものは0とする。
  - 診断の回答(`lqd2`)は、添字から語(8.1)を引き、新しい語IDに対応づけて `setId = legacy` の履歴として保存する(新しい診断セット A/B/C とは別扱い)。途中の回答も保存する。
- インポートは冪等にする。何度実行しても、状態が壊れたり二重加算されたりしない。実行前に現在の状態を自動バックアップする。
- 連続日数は最終活動日に依存する(6.5)。インポート直後は、最終活動日からの経過日数で連続が途切れる場合がある。インポート時に、その旨を画面に表示する。

### 8.4 新アプリのバックアップ
- 書き出し: 全状態を1つの JSON(`format: "lexicon-quest-android"`、`version`、`exportedAt`、各テーブル)で保存し、共有できる。
- 読み込み: 同じ形式を読み込む。バージョンが新しすぎる場合は拒否する。

### 8.5 Web版からの切り替え
- Web版は、Android版が使えるようになるまで使い続ける。
- 引き継ぎ用のバックアップは、切り替えの直前に Web版で書き出し直す(開発中に `private/` に置いたものは形式確認用で、引き継ぎには使わない)。

---

## 9. 非機能要件
- オフライン: 発音以外はネットワーク不要。
- 起動: コールドスタートでホーム表示まで2秒程度(目安)。JSONの読み込みは起動時に非同期で行う。
- 保存: レッスン完了ごとに保存する。強制終了で進捗を失わない。
- アクセシビリティ: 文字の拡大に追従する。色だけに頼らず、正誤にアイコンも併記する。
- プライバシー: Azure へ送るのは発音練習の音声のみ。保存はしない。

---

## 10. テスト
- `core` の単体テスト(必須): 間隔反復(6.4の例を網羅)、連続日数(境界: 1日/2日/凍結あり・なし)、XP計算、出題生成(誤答候補の条件)、インポート変換。
- `tools/` の検査スクリプトが、データ追加のたびに通ること(ID重複、診断セットの重複、練習文の音素網羅)。
- 実機での手動確認: マイク権限、録音、Azure 採点の往復、通知なし。

---

## 11. マイルストーン
1. リポジトリと環境、データの JSON 変換(`tools/` で `legacy/index.html` から取り出す。Word Components の分。語彙は難易度や診断セットを新たに決める必要があるため、3 で行う)
2. Word Components(重なりの整理を含む)
3. Vocabulary Lab(語彙の JSON 変換、整理、増量、診断の抜粋セット)
4. Rewards と、バックアップのインポート/エクスポート
5. 発音モジュール(まず単体で実機確認し、その後に練習文・弱点・音素練習)

各段階の終わりに、ビルドとテストが通ることを確認してからコミットする。

---

## 12. 未確定事項
- ラテン語根の頻度順のレベル再配置と、単元名の I/II/III の廃止(5.2)
- Azure Speech SDK の最低 SDK 要件(2章)
- Azure が返す IPA の実際の記号(7.3)
- 弱点の閾値(75)と習得判定の仕様(通算か連続か。現在は通算2回)
- 診断の難易度配分(3:3:2)
- 練習文の本数(最初は10本程度から)
