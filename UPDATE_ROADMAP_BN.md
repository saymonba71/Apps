# SMFTA Apps Build — কোড দেখে যাচাই করা আপডেট রোডম্যাপ

## যাচাইয়ের সারাংশ

রিপোজিটরির Android source, UI, worker, security ও test ফাইল দেখে নিচের বিষয়গুলো নিশ্চিত হয়েছে। তাই এগুলোকে “এখনো নেই” বলা হচ্ছে না; রোডম্যাপে উন্নতির সুযোগ হিসেবে রাখা হয়েছে।

### ইতিমধ্যে আছে

- GitHub Actions বিল্ডের status refresh, চলমান বিল্ডের polling, cancel, build history এবং artifact download/verification flow।
- Persistent WorkManager-ভিত্তিক build queue; dispatch অনিশ্চিত হলে duplicate build এড়াতে `NEEDS_REVIEW` state ব্যবহার করা হয়।
- Token/secret Android Keystore-এর AES-256-GCM দিয়ে encrypt করে রাখা; GitHub Authorization header ও AI-তে পাঠানোর source/log-এ secret redaction আছে।
- APK-এর SHA-256 হিসাব, signature/metadata পরীক্ষা; AAB-এর ZIP structure ও JAR signature যাচাই। AAB-এর package/version metadata-র জন্য `bundletool` এখনো নেই—এটি README-তেও সীমাবদ্ধতা হিসেবে উল্লেখ আছে।
- ZIP import-এ ৫০ MB input limit, ১০০ MB expanded-size limit, entry-count limit এবং path traversal check আছে।
- Repository picker-এ search, কিন্তু Project Library ও Build History-তে search/filter নেই।
- UI-এর অধিকাংশ লেখা ইংরেজিতে; বাংলা/ইংরেজি locale switch দেখা যায়নি।

## এই আপডেটে যোগ করা

- Project Library-তে project name, package name ও source type দিয়ে search; no-project/no-match empty state।
- Build History-তে project/repository/branch/build type search এবং All/Running/Success/Failure/Cancelled status filter।
- APK/AAB Library-তে artifact search, Verified only filter এবং no-match empty state।
- CI build চলাকালে debug signing-এর জন্য repository-তে অনুপস্থিত `debug.keystore`-এর ওপর নির্ভরতা সরানো হয়েছে; Android Gradle Plugin-এর standard generated debug keystore ব্যবহার হবে।

## এখন সবচেয়ে কাজে লাগবে

1. **বিল্ড সম্পন্ন হলে notification** — অ্যাপ background/বন্ধ থাকলেও সফল/ব্যর্থ বিল্ড ও artifact প্রস্তুত হওয়ার notification দেখানো; notification tap করলে সংশ্লিষ্ট run খোলা। বর্তমান notification channel থাকলেও build completion notification flow উন্নত করা যায়।
2. **বিল্ড ব্যর্থতার নির্দেশনা** — raw GitHub/Gradle error-এর পাশে সহজ ভাষায় সম্ভাব্য কারণ, করণীয় ও প্রাসঙ্গিক log অংশ দেখানো। AI Fixer আছে; উন্নতি হবে নির্ভুল rule-based diagnosis এবং AI পরামর্শের আগে diff/approval যোগ করলে।
3. **Artifact verification আরও পরিষ্কার করা** — বর্তমান APK SHA-256 ও signing/metadata check-এর ফল পৃথকভাবে বোঝানো; checksum কীসের সঙ্গে তুলনা হয়েছে তা দেখানো। বর্তমানে hash নিজে হিসাব হয়, স্বতন্ত্র trusted expected hash না থাকলে এটি tampering-এর বিরুদ্ধে তুলনামূলক যাচাই নয়। AAB-এর পূর্ণ metadata দরকার হলে `bundletool` সংযোজন/ব্যবহার বিবেচনা করা।
4. **Queue পরিচালনা** — queued item edit/remove/reorder, retry action এবং প্রতিটি state-এর ব্যবহারকারী-বোধ্য ব্যাখ্যা। Dispatch অনিশ্চিত হলে বর্তমান duplicate-safety বজায় রেখে “GitHub-এ যাচাই করুন” flow আরও সহজ করা।
5. **Project Library / Build History উন্নতি** — সার্চ, status/date filter, sort, empty state এবং আগের config দিয়ে rebuild। Repository picker-এ search ইতিমধ্যে আছে।
6. **বাংলা লোকালাইজেশন ও অ্যাক্সেসিবিলিটি** — বাংলা/ইংরেজি নির্বাচন, TalkBack content description, বড় font, contrast ও ছোট স্ক্রিনে UI পরীক্ষা।
7. **ড্রাফট ও পুনরুদ্ধার** — build configuration স্বয়ংক্রিয়ভাবে save, অসমাপ্ত import/build flow থেকে ফিরে আসা এবং crash/প্রসেস বন্ধের পর স্পষ্ট recovery।
8. **AI Fixer-এ নিরাপদ পরিবর্তন** — proposed file diff, কোন source/log পাঠানো হবে তার preview, apply করার আগে অনুমোদন এবং undo/backup। Secret redaction বর্তমানে আছে; preview এটির বিকল্প নয়, অতিরিক্ত নিশ্চয়তা।
9. **পরীক্ষা বাড়ানো** — queue recovery/duplicate prevention, secret redaction, ZIP traversal ও size limits, APK/AAB verify, WorkManager retry এবং ViewModel error states-এর automated test।

## সাজেস্ট করা অগ্রাধিকার

- **ছোট পরবর্তী আপডেট:** completion notification, queue-state/message polish, Project Library/History search, verification result-এর পরিষ্কার ব্যাখ্যা।
- **পরের ধাপ:** বাংলা localization, config draft recovery, failure diagnosis ও queue item management।
- **দীর্ঘমেয়াদি:** `bundletool` integration, AI diff/undo, বড় প্রজেক্টের performance ও richer build profiles।

## গ্রহণযোগ্যতার চেকলিস্ট

- Build background-এ শেষ হলে ব্যবহারকারী notification পান এবং সেখান থেকে সঠিক run খুলতে পারেন।
- Queue-র প্রতিটি state, retry ও `NEEDS_REVIEW`-এর করণীয় পরিষ্কার থাকে; অনিশ্চিত dispatch থেকে duplicate build হয় না।
- APK checksum/signature result ঠিক কী যাচাই করেছে তা UI-তে বোঝা যায়; hash-কে trusted external checksum হিসেবে ভুল বোঝানো হয় না।
- বাংলা ও ইংরেজি UI TalkBack এবং বড় font-এ ব্যবহারযোগ্য থাকে।
- নতুন security/import/queue আচরণের automated test CI-তে চালানো হয়।

## টেস্ট চালানোর অবস্থা

`./gradlew testDebugUnitTest` চালানোর চেষ্টা করা হয়েছে, কিন্তু এই পরিবেশে `services.gradle.org`-এ TLS/network connection ব্যর্থ হওয়ায় Gradle wrapper distribution ডাউনলোড হয়নি। তাই এই যাচাইয়ে test pass/fail নিশ্চিত করা যায়নি।