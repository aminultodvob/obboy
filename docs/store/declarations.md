# Answers for Play Console

Checked against Google's help pages in December 2026, by search: the pages themselves could not be opened from the build machine.
Read each question once more before you press Submit. You are the one who signs for these answers.

## App content
| Question | Answer | Why |
|---|---|---|
| Privacy policy | `https://obboy.shovon.bd/privacy.html`, once the website is up | Needed even though nothing is collected. The app shows the same facts under Privacy |
| Ads | No | There are none |
| App access | All of it works without a login | No account. Tell the reviewer: "Open Obboy and follow the three steps. Nothing needs a login." |
| Content rating | Category: utility. No to violence, sex, drugs, gambling, and to people talking to or sharing with each other in the app | The keyboard types; it has no way to send anything itself |
| Target audience | 13 and over | A younger audience brings the Families rules. Choose it only if you mean it |
| News, government, financial, health | No to all | |
| Advertising ID | No | The app has no internet permission and no `AD_ID` permission |

## Data safety
| Question | Answer | Why |
|---|---|---|
| Does the app collect or share any of the required kinds of user data? | **No** | Google calls data collected when it is sent off the phone. The app has no internet permission, checked in the final package by `scripts/check_apk.py` |

**Two things to know before you answer.**
1. *Learnt words, the clipboard and copied pictures* are kept on the phone only. Google does not count that as collecting.
2. *Voice typing* is the one place to think. The phone's speech service (usually Google's) hears the voice, not Obboy, and it may
   use the internet. It happens only when the person taps the microphone, after a page that says so. Google does not count a
   transfer as sharing when the person starts it and expects it, or agreed after a clear notice. We read that as "No". It is our
   reading, not a ruling from Google. If the form or a reviewer disagrees, declare *Audio, voice recordings*: shared, optional,
   for app functionality.

## Permissions, if asked
| Permission | Why |
|---|---|
| `RECORD_AUDIO` | Voice typing, asked for the first time the microphone is used |
| `VIBRATE` | A short buzz on a key press |
| Photos and videos | **Not asked for.** Pictures come through the phone's own picker, and screenshots from one folder the person shows the app in the phone's own page for folders. So the form about photo and video permissions should not come up |
