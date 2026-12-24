# BMS Training Tool for beatoraja（開発者向け）

使い方は[リポジトリのREADME](../README.md)を見てください。ここにはビルドと公開の手順だけを書きます。

## 仕組み

- `-javaagent` で読み込まれ、beatorajaの描画処理（`ApplicationListener`）を包んでパネルを重ねます。本体のファイルは書き換えません。
- beatoraja 0.9.0はランチャーとゲームを別プロセスで起動するため、`Agent` が `JDK_JAVA_OPTIONS` で子プロセスにも引き継ぎます。Windowsでのみ動作を確認しています。
- 本体の内部に依存しているので、beatorajaの更新で動かなくなることがあります。その場合はパネルだけが無効になり、理由が `beatoraja_log.xml` に残ります。
- 選曲の基準はWEB版と同じですが、「BPM 250超で同時押しが多い譜面をガチ押しにする」規則だけは使いません。

## ビルド

JDK 17以降、Node.js、beatoraja 0.9.0の `beatoraja.jar` が必要です。jarの場所は環境変数 `BEATORAJA_JAR` で指定します（既定は `C:\beatoraja\beatoraja.jar`）。

```bash
npm install
node plugin/scripts/release.js   # plugin/build/BMS-Training-Tool-<バージョン>.zip
```

## 確認

- `scripts/sandbox.js`: 手元のbeatorajaを読み取るだけで、試験用のコピー `plugin/sandbox` を作る（IRなし、場所は `BEATORAJA_DIR`）
- `scripts/sessioncheck.js`: プレー後の入れ替え・レベルアップ・上限を実データで確かめる
- `scripts/crosscheck.js`: 選曲結果をWEB版と実データで照合する

## 公開

1. `plugin/VERSION` と `plugin/package/release-notes.md` を更新する
2. 上の「ビルド」と「確認」を行う（beatoraja.jarを同梱できないため、GitHub Actionsではビルドしない）
3. `gh release create v<バージョン> plugin/build/BMS-Training-Tool-<バージョン>.zip --title "BMS Training Tool <バージョン>" --notes-file plugin/package/release-notes.md`
