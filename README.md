# BMS Training Tool

beatorajaのプレイ実績から、今の実力に合った練習曲を毎日提案するツールです。2つの版があります。

| | beatoraja組み込み版 | WEB版 |
| --- | --- | --- |
| 使う場所 | beatorajaの選曲画面 | ブラウザ（Chrome / Edge） |
| 選曲からプレーまで | 専コンだけで完結 | 曲はbeatorajaで自分で探す |
| 対応 | beatoraja 0.9.0（Windows） | beatoraja全般 |
| 入手 | **[ダウンロード](https://github.com/hamaaaachi/bms-training-tool/releases/latest)** | **[開く](https://tinyurl.com/bms-training-tool)** |

# beatoraja組み込み版

![選曲画面に重ねて表示した今日の3曲](plugin/docs/panel.jpg)

## 導入

1. beatorajaを終了する
2. [ダウンロードしたZIP](https://github.com/hamaaaachi/bms-training-tool/releases/latest)の中身を全部、`beatoraja.jar` と同じフォルダに置く
   - `beatoraja.l4j.ini` がすでにある場合は上書きせず、`-javaagent:bms-training-tool/bms-training-tool.jar` の1行を足す
3. いつもどおり `beatoraja.exe` で起動する。`beatoraja.exe` を使っていない場合は `start-with-training-tool.bat` で起動する

選曲画面の左端に「トレーニング」と出れば成功です。外すときは、置いたファイルを全部消します（`beatoraja.l4j.ini` を残して `bms-training-tool` だけを消すと、beatorajaが起動しなくなります）。

## 操作

| ボタン | 動作 |
| --- | --- |
| E3 / Tabキー | ツールを開く・閉じる（E3長押しは、押している間だけ表示） |
| 1 / 3 / 5 | その曲の場所へ移動。もう一度押すとプレー |
| 2 / 4 | レベルを下げる / 上げる |
| 6 | テーマ切り替え |
| 7 | 別の3曲 |
| E4 | オプション（上限、レベルアップ幅、モード） |
| START / SELECT | beatorajaのオプション。離すとツールに戻る |

E3・E4は、START・SELECTより後ろの番号の、何も割り当てていないボタンです。該当するボタンがないコントローラーでは、Tabキーとマウスで操作できます。

- 3曲のどれかをリザルトまで遊ぶと、その曲だけが入れ替わります。レベルが上がったときは3曲とも入れ替わります
- beatorajaの曲とスコアのデータベースは読むだけです。判定やスコアの処理には触りません
- 記録は `bms-training-tool\data` に保存し、どこにも送信しません。通信するのは難易度表のダウンロードだけです
- 表示されないときは、`beatoraja_log.xml` の「BMS Training Tool」の行に理由が残ります

非公式のツールで、beatorajaの作者とは関係ありません。開発者向けの説明は [plugin/README.md](plugin/README.md) にあります。

# WEB版

**[BMS Training Toolを開く](https://tinyurl.com/bms-training-tool)**

## 使い方

上のURLをChromeかEdgeで開いてください(FirefoxやSafariはフォルダ読み込みとコントローラー連携に必要なAPIに対応していないため動作しません)。

初回は「フォルダを選択」からbeatorajaをインストールしたフォルダ(`beatoraja.exe`がある場所)を選びます。ブラウザから「フォルダへのアクセスを許可しますか」という確認が出るので、許可してください。あとは自動でプレイヤー情報を読み込み、今日のおすすめ3曲が表示されます。次に開いたときも前回の続きから自動で再開します。

読み込んだデータはブラウザ内(IndexedDB)に保存されるだけで、どこにも送信されません。

## できること

- Satellite / Stella・発狂BMS難易度表・第2発狂難易度表・発狂BMS難度推定表 EASY・Scramble難易度表の7key譜面から、テーマ(ガチ押し/中速/高速/ディレイ/おまかせ)ごとに3曲提案
  - 「中速」はBPM130-165付近の曲を優先しますが、ガチ押し/ディレイ/高速(BPM180以上)のどれにも当てはまらない曲は消去法で中速に含まれるため、実際にはBPMの幅が比較的広い曲が選ばれることがあります
- 同じ条件なら、未プレイ→Failed→Easy→…の順に練習の必要度が高い曲を優先して選ぶ。さらに同条件ならプレイ回数が少ない曲を優先する
- 自分のクリアランプから「そろそろ全滅し始めるレベル(上限)」を検出し、1曲プレイするたびにその上限に向けて自動でレベルを上げていく。上限は自分で固定することもできる
- レベルを上げる頻度は「レベルアップ幅」で調整できる(既定は1曲で1レベル。2曲で1レベル、1曲で2レベルなども選べる)
- 1曲プレイ後、自動で次の3曲を表示。無駄なクリック操作がありません
- 打鍵数・スクラッチ回数の記録とカレンダー表示。PHOENIXWAN / INFINITASコントローラーはWebHIDで直接読み取り、それ以外はGamepad API経由で計測
- 日本語 / English / 한국어 切り替え

## 困ったとき

- 「beatorajaのフォルダが見つかりません」と出る → 選んだフォルダに`songdata.db`があるか確認してください。beatorajaで一度もプレイしていないと検索できません
- 打鍵数が反応しない → 画面上部のコントローラー表示を確認してください。他のソフトがコントローラーを専有していないかも確認してください
- フォルダ選択やコントローラー接続のボタンが動かない → Chrome/Edgeの最新版で開いているか確認してください
- 曲数が少ない/特定の曲が全然出てこない → このツールは、最初に選んだbeatorajaフォルダの中に譜面データ(.bms/.bme等)があることを前提に解析しています。beatorajaの設定で譜面フォルダをインストール先以外(別ドライブ等)に置いている場合、そのフォルダをブラウザが直接読めないため候補から外れます。「譜面フォルダを追加で選択」からそのフォルダを追加で許可すると解決することがありますが、フォルダ名の一致で探す簡易的な仕組みのためうまく検出できないケースもあります。改善しない場合は、譜面データそのものをbeatorajaフォルダの中に移動するのが一番確実です

## データについて

選曲には以下の難易度表データを使っています。譜面ファイルそのものは配布しておらず、手元のbeatorajaフォルダをブラウザから直接読むだけです。

- [Satellite](https://stellabms.xyz/sl/) / [Stella](https://stellabms.xyz/st/)
- [発狂BMS難易度表](https://mirai-yokohama.sakura.ne.jp/bms/)
- [第2発狂難易度表](http://bmsnormal2.syuriken.jp/table_insane.html)
- [発狂BMS難度推定表](http://walkure.net/hakkyou/for_glassist/bms/)(EASY)
- [Scramble難易度表](https://egret9.github.io/Scramble/)

このほか、「ガチ押し」「ディレイ」テーマの選曲精度を上げる参考データとして、以下の難易度表も取り込んでいます。BPMやノーツパターンからの自動分類だけでは拾いきれない曲を、これらの表への掲載を手がかりに優先的に拾い上げています。

- [ウーデオシ小学校難易度表](https://lets-go-time-hell.github.io/Arm-Shougakkou-table/) / [Gachimijoy](https://su-565fx.github.io/Gachimijoy/) (ガチ押し系の参考)
- [ディレイjoy](https://lets-go-time-hell.github.io/Delay-joy-table/) / [Delay小学校難易度表](https://wrench616.github.io/Delay/) (ディレイ系の参考)

難易度表のデータは `web/scripts/update-tables.js` で取得し、GitHub Actionsで毎日自動更新しています。

<details>
<summary>WEB版の開発(ソースからビルドしたい人向け)</summary>

```bash
npm install
npm run web:build   # web/dist にビルド
npm run web:serve   # http://localhost:8080 でローカル確認
```

デプロイはGitHub Actions経由でGitHub Pagesへ自動で反映されます。

</details>

## 安全性について

exeのダウンロードは不要で、ブラウザで開くだけです。プレイ実績やフォルダの中身は外部に送信されず、全部ブラウザの中(IndexedDB)に保存されるだけです。通信するのは難易度表のデータ(公開されている曲名・難易度の一覧)だけです。

読み込めるのは選んだフォルダの中だけで、書き換えや削除はしません(読み取り専用)。許可はブラウザのサイト設定からいつでも取り消せます。

コードは[GitHubで公開](https://github.com/hamaaaachi/bms-training-tool)しています。

使用は自己責任でお願いします。

## ライセンス

[MIT License](./LICENSE)

---

開発者: [@hamapuyo](https://x.com/hamapuyo)
