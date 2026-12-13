# 動態島 R9 (AQUOS R9 專屬 iPhone 動態島)

專為 **SHARP AQUOS R9** (6.5 吋 Pro IGZO OLED 置中挖孔螢幕) 打造的 Android 動態島專案，內建 GitHub Actions 自動編譯腳本，上傳 GitHub 即可直接產出安裝檔 APK。

## 核心功能
- **iPhone 原生膠囊形狀與比例**：精準 `128dp × 37dp` 膠囊曲線（`cornerRadius = height / 2`）、純 OLED 黑底搭配微細邊框，與挖孔鏡頭無縫融合。
- **常駐 / 不常駐自由切換**：可設定平時常駐在鏡頭處，或關閉常駐改為僅在音樂、通話、錄影時自動彈出。
- **AQUOS R9 精準對位**：透過 Android `DisplayCutout` API 自動讀取挖孔中心座標，並提供 X / Y 軸與長寬即時微調滑桿。
- **支援橫屏與全屏**：使用 `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` 與高優先權覆蓋層，看影片、玩全屏遊戲旋轉螢幕皆可自動適配（支援橫屏置中或跟隨實體鏡頭側邊）。
- **音樂程式上島**：支援 Spotify、YouTube Music、Apple Music、KKBOX、YouTube 等所有標準媒體程式，收合時顯示專輯封面與彩色動態音波條，點擊即可彈性展開完整控制卡片（上一首 / 播放暫停 / 下一首 / 進度條，點擊外部或上滑自動收合）。
- **通話黃點 & 錄影紅點**：
  - 通話中（電話、LINE、Messenger、Discord 等）：島嶼亮起 **黃色指示點 (`#FFCC00`)** 與通話計時。
  - 錄影 / 螢幕錄影中：島嶼亮起閃爍 **紅色指示點 (`#FF3B30`)**。

## 如何在 GitHub 自動編譯 APK
1. 在 GitHub 建立一個新的 Repository（公開或私人皆可）。
2. 將本 ZIP 解壓縮後的**所有檔案與資料夾**（務必包含 `.github/workflows/build-apk.yml`）上傳至 GitHub 的 `main` 分支。
3. 點擊 Repository 上方的 **Actions** 分頁。
4. 等待 **Build AQUOS R9 Dynamic Island APK** 跑完出現綠色勾勾（約 2～3 分鐘）。
5. 點進該次執行紀錄，在最下方的 **Artifacts** 下載 `AQUOS-R9-DynamicIsland-APK`，解壓縮即得 `AQUOS-R9-DynamicIsland.apk`，傳到 AQUOS R9 安裝即可！

## 安裝後設定步驟（重要）
1. 開啟「動態島 R9」App。
2. 開啟 **1. 無障礙核心**（用於覆蓋挖孔鏡頭、橫屏與全屏介面）。
3. 開啟 **2. 通知存取權**（讓音樂 App 與通話/錄影狀態順利上島）。
4. 可直接按下方「模擬通話(黃點) / 模擬錄影(紅點) / 模擬音樂」即時測試並微調位置。
