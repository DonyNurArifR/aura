# AURA privacy policy

Effective 2026-12-29. AURA is a free, open-source assistant app. This page says what it does with your data. The source code is public, so you can check every claim: https://github.com/DonyNurArifR/aura

## The short version
- AURA runs its language model **on your phone**. Your chats, notes, saved facts and search index stay on your phone.
- AURA has **no accounts, no ads, no analytics, no crash reporting and no trackers**. The developer receives nothing from the app.
- The app uses the internet for two things only: downloading models, and, only if you turn it on, searching the web and reading web pages you approve.

## What is stored on your phone
Chats, notes, saved facts about you, settings, the models you downloaded, and an index of your notes and facts used to search by meaning. It is kept in the app's private storage, is excluded from Android backup, and is not encrypted by AURA itself (it relies on Android's file encryption while the phone is locked). The index is made from your text, so treat it as being as sensitive as the text. You can delete chats and notes in the app. Uninstalling AURA removes everything it stored.

## What leaves your phone
1. **Model downloads.** When you download a model, your phone connects to Hugging Face (huggingface.co) over HTTPS. Hugging Face can send the download on to its own file servers, over HTTPS too. Hugging Face and those servers can see your IP address and which file you asked for, under their own policy. AURA checks the file's size and hash after downloading.
2. **Web search and page reading, off by default.** If you turn on "Let AURA search the web" and set a search address, then each time the model asks to search, AURA shows you the exact words and the website they will be sent to, and sends them only if you allow it. The search address is one you choose, so that website sees the words and your IP address, under its own policy. The model writes the search words, so they can contain things from your chat. When the model asks to read a page, AURA shows you the address and fetches it directly from that website, only if you allow it. AURA respects robots.txt, keeps no cookies, and does not log in to sites.
3. **Things you share.** "Report this reply" opens Android's share sheet with a note that holds that one reply. AURA sends nothing: you read it and choose whether and where it goes. Calls and messages that AURA prepares only open your dialer or messaging app; you press call or send.

Nothing else is sent. Your chats are never sent to the developer or used to train anything.

## Permissions and why
- **Microphone:** only after you tap the microphone, to turn speech into text on the phone. AURA asks Android for the phone's own on-device recogniser, or uses a voice model you downloaded. Audio is kept in memory and is not saved or sent.
- **Contacts (read):** only if you turn on contacts, so the model can look up a name to prepare a call or message.
- **Calendar (read and write):** only if you turn on the calendar. Creating, changing and deleting events ask you first.
- **Alarm:** lets AURA open the clock app with an alarm or timer filled in. You save it there.
- **Notifications and a foreground service:** to show the progress of a model download, which can take a while.
- **Internet:** for the two uses above.
Every tool that changes something asks you first, and each group of tools is off until you turn it on in Settings.

## The models
The language models are made by other companies and run on your phone. Their licences are shown in the app (Models) and in Settings, Open-source notices. A model can give wrong or harmful answers. Do not rely on it for medical, legal or financial decisions.

## Accounts
AURA has no accounts and no sign-in, so there is no account to delete. To remove your data, delete chats, notes and saved facts in the app, or uninstall AURA.

## Children
AURA is not made for children under 13 and does not knowingly collect anything from anyone.

## Changes and contact
If this policy changes, the new text is published at this address with a new date. To ask a question or report a problem, open an issue at https://github.com/DonyNurArifR/aura/issues. To report a security problem privately, use the repository's Security tab ("Report a vulnerability").
