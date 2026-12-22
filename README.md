# Short Uploader (Android)

ऐप जो वीडियो की कतार बनाकर रोज़ सुबह 6:00 बजे (समय बदल सकते हैं) एक वीडियो YouTube, Facebook और Instagram पर शीर्षक व विवरण के साथ अपलोड करता है।

## सुविधाएँ
- वीडियो कतार (30+ वीडियो जोड़ सकते हैं; गैलरी से चुनें, शीर्षक व विवरण लिखें)
- रोज़ निर्धारित समय पर एक वीडियो अपलोड (WorkManager, फ़ोन रिबूट पर भी फिर से सेट)
- YouTube (Data API v3, refresh token), Facebook Page (Graph API), Instagram Reels (Graph API, public `video_url` आवश्यक)
- हिंदी UI + ऐप के अंदर सेटअप गाइड
- हर वीडियो की स्थिति: बाकी / हो रहा / हो गया / विफल + त्रुटि संदेश

## APK कैसे बनाएँ

### तरीका 1: GitHub Actions (सबसे आसान)
1. इस फ़ोल्डर को GitHub रिपॉज़िटरी में पुश करें (main branch)।
2. Actions टैब → "Build APK" → चलने दें।
3. आर्टिफैक्ट `ShortUploader-debug-apk` डाउनलोड करें (अंदर APK)।

### तरीका 2: Android Studio
प्रोजेक्ट खोलें → Build → Build APK(s)।

## API सेटअप
- **YouTube**: Google Cloud Console → YouTube Data API v3 चालू करें → OAuth Client (Desktop) बनाएँ → OAuth Playground से `youtube.upload` स्कोप का Refresh Token लें।
- **Facebook**: developers.facebook.com पर App बनाएँ → Page access token, Page ID डालें।
- **Instagram**: IG Business account को Page से जोड़ें → IG User ID + access token डालें। Reels के लिए विवरण के अंत में `#url=https://public-video-url` जोड़ें, क्योंकि Instagram Graph API सीधी फ़ाइल अपलोड स्वीकार नहीं करता।

## ध्यान दें
- WorkManager समय लगभग सटीक होता है (कुछ मिनट देरी संभव)।
- फ़ोन की बैटरी ऑप्टिमाइज़ेशन/कम-बैटरी मोड बंद रखें।
- Instagram/Facebook टोकन की अवधि सीमित होती है—समय पर रिन्यू करें।
