# fixtures

Web版バックアップのインポート用テストデータ(SPEC 8.1 / 8.2)。値はすべて架空で、実データ(`private/`、コミットしない)からは写していない。

| ファイル | 内容 |
|---|---|
| `legacy_backup_sample.txt` | 正しい `LQ1.` コード(末尾に改行あり) |
| `legacy_backup_sample.json` | 同じ内容を読める形に展開した JSON(`{s, d}`) |
| `legacy_backup_invalid_prefix.txt` | 接頭辞が `LQ2.` の不正なコード(拒否されるべきもの) |

サンプルに含めた境界例:
- `sr` の要素キーで別形を含むもの(`e:0:ab-/abs-`)、複数単元のキー、stage 5 の項目
- 単語帳の句(`take issue with`)、`e: null`、`box`/`due` の残骸
- Web版データにない手動追加語(`zephyrine`)
- `-` を含むパックキー(`ielts-context-1`)
- 途中の診断(10問。`c` / `u` / 選んだ定義文)
- 絵文字のアバター(UTF-8 の非ASCII)と、引き継がない `nb`
