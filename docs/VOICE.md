# Voice: languages, custom voices, the owner's own voice

## How speaking works

```
Announcement (PaymentReceived 250)
   └─▶ PhraseBook for the setting "language" (hi → HindiPhrases)
          └─▶ Utterance: text "250 रुपये प्राप्त हुए"
                         tokens [chime, n_2, hundred, n_50, rupees, received]
                 └─▶ engine: voice pack (if selected, same language, has every clip) → plays clip files
                             otherwise text-to-speech → reads the text
```

Code: `logic/.../voice/Voice.kt` (phrases, tokens, numbers), `app/.../voice/` (engines).

## Adding a language (e.g. Tamil)

1. In `logic/.../voice/Voice.kt`, copy `EnglishPhrases` to `TamilPhrases`:
   `code = "ta"`, `displayName = "தமிழ்"`, `locale = "ta-IN"`, and write each sentence + tokens
   in the order the language says them.
2. Register: in `PhraseBooks.init` add `register(TamilPhrases)`.
3. Add tests in `VoiceTest` for the exact sentences.
4. Screen labels: modes use `if (language == "hi") … else …`. For a third language, add a small
   string table per mode or move labels into a `Strings` object keyed by language.
5. On the phone: Text-to-speech settings → install Tamil voice data. Setup → Language → தமிழ்.

## Recorded voice packs

For languages TTS speaks badly, a nicer voice, or **the shop owner's own voice**.

### What to record

One short audio file per clip (trim silence at both ends; same volume for all):

| Clip | Hindi example | English example |
|------|---------------|-----------------|
| `chime` | (a short ding) | |
| `n_0` … `n_99` | शून्य, एक, … इक्यावन … निन्यानवे | zero … ninety nine |
| `hundred`, `thousand`, `lakh`, `crore` | सौ, हज़ार, लाख, करोड़ | hundred, thousand, lakh, crore |
| `rupees`, `paise` | रुपये, पैसे | rupees, paise |
| `received` | प्राप्त हुए | received |
| `and` | (unused in Hindi phrases) | and |
| `token_number`, `counter` | टोकन नंबर, काउंटर | token number, counter |
| `test` | आवाज़ ठीक है | sound check OK |

The order is decided by the phrase book. Hindi payment = `[chime] n_2 hundred n_50 rupees received`.
English = `[chime] received n_2 hundred n_50 rupees`.

### Make the pack

```
my-pack/
  manifest.json      {"id":"papa-hi","name":"Papa (Hindi)","language":"hi","format":"m4a"}
  chime.m4a  n_0.m4a … n_99.m4a  hundred.m4a … received.m4a …
```
`format` can be `m4a`, `mp3`, `ogg` or `wav` (all clips the same). Then:
```bash
python tools/voicepack_check.py my-pack     # lists missing clips, writes papa-hi.zip, prints SHA-256
```
Upload the zip to an HTTPS URL and push a policy:
```json
"settings": {"voicePackUrl": "https://…/papa-hi.zip", "voicePackSha256": "<printed hash>", "voicePack": "papa-hi"}
```
If a clip is missing for some announcement, that one falls back to TTS automatically.

### The owner's own voice (planned, see FUTURE.md)

A "Record my voice" screen in the setup panel would walk through `IndianNumbers.allClipKeys()`
one by one, record each with the mic (enable `microphone` only during recording), save into
`files/voicepacks/own-<lang>/` with a manifest, and select it. No other code changes needed:
the engine already plays any pack in that folder.

### Cloud / AI voices (later)

Implement `VoiceEngine` (e.g. fetch audio from your backend, cache per number), add a choice in
`Voice.engineFor`. Keep TTS as the offline fallback.
