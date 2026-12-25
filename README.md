<div align="center">
  <img src="docs/assets/komapop-icon.png" width="72" alt="KomaPop icon" />
  <h1>KomaPop</h1>
  <p>拿手機拍實體日本漫畫就能看繁體中文翻譯的 Android 小工具。</p>
  <p>
    <a href="https://matthew930823.github.io/KomaPop/">下載頁（含安裝說明）</a>
    ·
    <a href="https://github.com/matthew930823/KomaPop/releases/latest">最新 APK（Android 8.0+）</a>
  </p>
</div>

<br />

市面上的漫畫翻譯 App 翻出來的口吻大多有點怪，直排氣泡也常排得很難看，乾脆自己寫一個 Android 工具。直接用自己的 Google AI Studio 免費額度，不用訂閱也不用付費。

## 介面預覽

<p align="center">
  <img src="docs/screenshots/camera.webp" width="190" alt="相機連拍與背景翻譯進度" />
  <img src="docs/screenshots/reader-overlay.webp" width="190" alt="漢化覆蓋直排閱讀" />
  <img src="docs/screenshots/reader-script.webp" width="190" alt="編號腳本模式" />
  <img src="docs/screenshots/books.webp" width="190" alt="書櫃與譯名表" />
</p>

<sub>註：以上為目前介面的設計預覽圖，實際翻譯結果會依拍攝的光線、角度與選用的漫畫內容而有所不同。</sub>

## 怎麼開始用

1. 到 [Releases](https://github.com/matthew930823/KomaPop/releases/latest) 下載最新版的 `.apk` 並安裝（系統若跳出「未知來源應用程式」提示，允許瀏覽器或檔案管理員安裝即可）。
2. 到 [Google AI Studio](https://aistudio.google.com/apikey) 登入 Google 帳號，免費建一組 API Key（不用綁信用卡）。
3. 打開 KomaPop → 點右上角設定 → 貼上 API Key 儲存，回到相機輸入這次要看的漫畫書名就能開始拍。

## 主要功能

- **漢化覆蓋 / 編號腳本一鍵切換**：覆蓋模式支援直排嵌字，長按眼睛按鈕隨時看原圖；腳本模式方便對照日文原文與補充註解。
- **單拍即看 / 連拍背景翻譯**：連拍或相簿一次多選照片後，就算切去其他 App 或關閉螢幕，系統仍會在背景逐頁依序翻譯（前一頁摘要自動帶給下一頁）；狀態列即時顯示進度並附「停止」鈕，全部翻完通知點擊即可開書閱讀。
- **跨頁直橫拍偵測**：切到跨頁模式時，手機拿直的或橫的都能自動對應書頁方向。
- **單句單字文法解析 & 日文單字本**：點開任何氣泡按「單字文法」，會列出整句平假名讀音、重點單字（含漫畫口語縮寫還原成原形，像 `知ってる → 知っている`）與句型說明，解析完自動存進本機不重複耗額度；喜歡或想背的單字按 `★` 收藏到單字本，可搜尋、單獨聽發音、也能開「遮住中文複習」。
- **日文語音朗讀**：氣泡原句與單字都能直接聽日文念法（支援 `0.75x` 慢速），適合順便練聽力。
- **分本保存與詞彙記憶**：依作品分開存翻譯紀錄、角色譯名表與前幾頁摘要，內建常見日漫書名選單。
- **免費模型自動接力**：某個模型塞車或今日額度滿了會自動切下一個，平常使用不用自己管模型名稱。

## 隱私說明

API Key、書櫃資料與拍下來的書頁都只存在你自己手機裡。App 會直接把照片送往你設定的 Google AI Studio API，沒有中繼伺服器，也不會收集任何使用資料。

## 自行編譯

需要 JDK 17 與 Android SDK（`compileSdk 37` / `minSdk 26`）：

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

若要打包簽名版 Release APK，請在專案根目錄建立 `keystore.properties`（已加入 `.gitignore`，不會被提交）：

```properties
storeFile=/path/to/your-release.jks
storePassword=你的密碼
keyAlias=你的別名
keyPassword=你的密碼
```

之後執行：

```powershell
.\gradlew.bat assembleRelease
```

## 授權

僅供個人學習與閱讀實體漫畫使用。
