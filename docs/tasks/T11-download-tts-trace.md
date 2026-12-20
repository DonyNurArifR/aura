# T11: Background download, spoken replies, trace toggle
Read app/src/live (LiveStore.kt, MainActivity.kt, AndroidManifest.xml), app/src/main/kotlin/com/aura/app/ui (AppNav,
components/Components.kt `Platform`, screens/AssistantScreen.kt, screens/SettingsScreen.kt), data/AppStore.kt, live/Persisted.kt.
1. app/src/live/kotlin/com/aura/app/live/DownloadService.kt: a dataSync foreground service that keeps the process alive with an
   ongoing low-priority notification while any model download is active, and stops when none is. LiveStore starts and stops it.
   Manifest: FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS, the service with foregroundServiceType.
   Request POST_NOTIFICATIONS at most when a download starts is not required; requesting it in MainActivity is fine.
2. Spoken replies: Settings gets `speakReplies: Boolean = false` (persist it, optBoolean for old files), a switch in Settings shown
   only when Platform.speak != null, and `speak: ((String) -> Unit)?` on Platform. Live MainActivity implements it with Android
   TextToSpeech using only voices that do not need a network connection; if none exists, pass null. AssistantScreen speaks each
   new finished agent message once when the setting is on. Shut TTS down in onDestroy.
3. "Show execution trace" (settings.showTrace): when off, the task card in AssistantScreen hides the step lines but keeps status
   and Details.
Do not touch core/ or app/src/main/kotlin/com/aura/app/tools. No new dependencies. No build, no git, no graphify.
