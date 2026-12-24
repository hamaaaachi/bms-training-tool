BMS Training Tool for beatoraja 0.9.0
=====================================

beatorajaの選曲画面に、難易度表からの「今日の3曲」を重ねて表示するツールです。
専コンだけで選んで、そのままプレーできます。

必要なもの
----------
- beatoraja 0.9.0（Windows）
- 難易度表に載っている7鍵の譜面（beatorajaに読み込み済みのもの）

導入
----
1. beatorajaを終了します。
2. このZIPの中身を全部、beatoraja.jar と同じフォルダに置きます。
   beatoraja.l4j.ini がすでにある場合は上書きせず、次の1行を足してください。
     -javaagent:bms-training-tool/bms-training-tool.jar
3. いつもどおり beatoraja.exe で起動します。
   beatoraja.exe を使っていない場合は start-with-training-tool.bat で起動します。

選曲画面の左端に「トレーニング」と出れば成功です。

操作
----
E3 または Tab ... ツールを開く／閉じる（E3長押しは、押している間だけ表示）
1 / 3 / 5     ... その曲の場所へ移動。もう一度押すとプレー
2 / 4         ... レベルを下げる／上げる
6             ... テーマ切り替え
7             ... 別の3曲
E4            ... オプション（上限、レベルアップ幅、モード）
START / SELECT ... beatorajaのオプション。離すとツールに戻ります

E3・E4は、START・SELECTより後ろの番号の、何も割り当てていないボタンです。
該当するボタンがないコントローラーでは、Tabキーとマウスで操作できます。

困ったとき
----------
- 何も表示されない
  → beatoraja.jar と同じフォルダに bms-training-tool フォルダがあるか確認し、
    start-with-training-tool.bat で起動してみてください。
    beatoraja_log.xml の「BMS Training Tool」の行に理由が残ります。
- beatorajaが起動しなくなった
  → bms-training-tool フォルダだけを消した場合に起きます。
    beatoraja.l4j.ini も一緒に消してください。
- 曲が出ない
  → レベルを変えるか、beatorajaで「楽曲読み込み」をしてください。

外し方
------
bms-training-tool フォルダ、beatoraja.l4j.ini、start-with-training-tool.bat を
消してください（beatoraja.l4j.ini に自分の設定がある場合は、足した1行だけを消します）。

データと通信
------------
- beatorajaの曲とスコアのデータベースは読むだけで、書き換えません。
- ツールの記録は bms-training-tool\data に保存します。どこにも送信しません。
- 通信するのは、1日1回ほどの難易度表のダウンロードだけです。

非公式のツールです。beatorajaの作者とは関係ありません。使用は自己責任でお願いします。
https://github.com/hamaaaachi/bms-training-tool
開発者: @hamapuyo (https://x.com/hamapuyo)
