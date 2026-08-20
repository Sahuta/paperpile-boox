# Paper Finder for Boox

PaperpileのBibTeXを読み込んで一覧化するBoox向けアプリ。
bibtexをもとに著者・タイトル・年・誌名・ラベル・abstractの検索に対応。
PDFをNeoReader等の外部ビューアで開く。

- 管理はPaperpile、閲覧はBoox＋NeoReaderという運用向け。
- BibTeXにPDFパスが無いため、選んだフォルダ配下のPDFファイル名と
  「著者・年・タイトル」で自動照合してPDFを紐づける。
- PDFは Storage Access Framework の content:// URI で開くため、
  Android の file:// 制限（FileUriExposedException）を回避する。

## ビルド（GitHub Actionsで自動）

ローカルにAndroid SDKは不要。GitHubに置くとクラウドでAPKが生成される。

1. GitHubで新しいリポジトリを作る（Publicでも Privateでも可）。
2. このフォルダの中身を一式アップロード（`.github` フォルダも含める）。
   - Web UIなら「uploading an existing file」でドラッグ＆ドロップ、
     またはローカルで:
     ```
     git init
     git add .
     git commit -m "init"
     git branch -M main
     git remote add origin https://github.com/<あなた>/<リポジトリ>.git
     git push -u origin main
     ```
3. push すると Actions が自動で走る。リポジトリの「Actions」タブ →
   最新の実行 → 下部「Artifacts」の `paper-finder-apk` をダウンロード。
   中身が `app-debug.apk`。
   - 手動再実行は Actions タブの「Build APK」→「Run workflow」。

デバッグ署名APKなので、そのままサイドロードで入る（ストア公開用ではない）。

## Booxへのインストール

1. `app-debug.apk` をBooxに転送（USB、BooxDrop、クラウド等）。
2. 設定で「提供元不明のアプリ / Unknown sources」を許可。
3. APKをタップしてインストール。「Paper Finder」が起動一覧に出る。

## 使い方

1. **BibTeX選択**：Paperpileから書き出した `.bib` を選ぶ。
   - Paperpile: 右上のメニュー → Export → BibTeX、または
     プロフィール → Workflows and Integrations → BibTeX Export で
     Google Driveへ自動書き出ししたファイルを使う。
2. **フォルダ選択**：PDFの入ったフォルダを選ぶ（例：Google Driveを同期した
   `Paperpile` または `All Papers`）。配下のPDFを再帰的に読み、各文献に照合。
  PaperpileフォルダがGoogleDriveにある場合FolderSyncを使って特定フォルダにダウンロードしておくと良い。
3. 検索して項目をタップ →「**PDFを開く**」→ 開くアプリでNeoReaderを選ぶ。
   NeoReaderを既定にすれば以後は一発で開く。
4. PDFを追加したら「**再スキャン**」。BibTeXと索引は端末に保存され次回自動復元。

## 照合について

Paperpileの既定PDF名「`著者 年 - タイトル.pdf`」に合わせ、
著者姓・年・タイトル語の一致でスコアリング（しきい値以上で採用）。
命名をカスタムしていても語の重なりで拾う。一致しない場合は「PDF未一致」と表示。

## 構成

```
settings.gradle.kts / build.gradle.kts / gradle.properties
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/java/com/example/paperfinder/MainActivity.kt   … WebView + SAF列挙 + intentオープン
app/src/main/assets/index.html                              … 検索UI（パーサ・照合・描画）
.github/workflows/build.yml                                 … 自動ビルド
```

主要バージョン: Android Gradle Plugin 8.5.2 / Gradle 8.9 / Kotlin 1.9.24 /
compileSdk 34 / minSdk 24。
