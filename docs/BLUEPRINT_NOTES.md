# Sahachor: design decisions that sit inside the master blueprint

Nothing here changes the blueprint modules; each item extends one of them.

| Decision | Blueprint module | Notes |
|---|---|---|
| One content, many files: pdf, docx, odt, xlsx, ods, csv, pptx, zip | M4 Document Studio | The model sends one structured content; the app renders every requested format with the same theme. |
| Six colour themes shared by every format | M4 | `Palette` in `docs/DocSpec.kt`. |
| LIFE EASY logo and name on PDF, Word, ODT and PowerPoint | M4 | Logo is `res/drawable-nodpi/life_easy_logo.png`. Spreadsheets and CSV stay clean (data files). |
| Removing the branding is a paid feature later | new, monetisation | `Entitlements.isPro` is false for now. The AI tools get no way to switch branding off. A later phase connects it to Google Play Billing. A user can still edit a finished PDF in another program; that cannot be prevented and is accepted. |
| Google Sheets / Docs / Slides: open from the Documents tab | M4, M13 | Files are standard formats, so Google apps open them. Creating native Google files needs Google sign-in (OAuth) and comes later with M13 integrations. |
| Formula safety (no HYPERLINK, WEBSERVICE, IMPORT*) and CSV injection guard | Security | `SafeFormula` in `docs/Sheets.kt`. |
| Phone actions use system screens (alarm, timer, calendar, dial, SMS/email draft, maps, share, open app) | M7 Phone Control | No risky permissions; dial, SMS and email need the user's confirmation. |
| Several models per API key with automatic fallback; keys rotate on rate limits | LLM router | `ModelFallback`, `ModelProbe`. |

| Live "thinking" indicator with status text, seconds counter and a Stop button | UX, agent engine | `ThinkingIndicator`; `AgentEngine.onStatus`; the job is cancellable end to end. Runs offline (no web embed). |
| Encrypted vault opened with fingerprint or screen lock | M10 Security Vault | Files and file names AES-256-GCM, key in the Android Keystore; never visible to the AI tools; locks when the app leaves the screen. |
| App lock and screenshot block (optional, in Settings) | M10 | System BiometricPrompt with PIN/pattern fallback. |
| Settings: keys (masked), theme, pinned document colour, security, clear chat | UI | `SettingsScreen`. |

| Voice: speak commands (Bengali or English) and optional spoken answers | M12 Voice | `VoiceInput` (the phone's recognizer) and `Speaker` (text-to-speech). Spoken sentences go through the same agent and confirmation gate as typed ones. |
| 3D loader (turning cube behind the bird) | M12 3D | `Mesh3D` is plain maths drawn on a Compose canvas: offline, no web view. A model viewer (three.js) stays on the roadmap. |
| "Drive-এ পাঠান": creates native Google Docs/Sheets/Slides in the user's Drive | M13 Integrations | `drive.file` scope only; needs the one-time setup in `docs/GOOGLE_SETUP.md`. |
| Paid tier that removes the branding (Google Play subscription `remove_branding`) | monetisation | `BillingManager` sets `Entitlements`; setup in `docs/BILLING_SETUP.md`. Works only for Play Store installs. |

| Web Watcher: watch a website for new documents, read them with the user's own AI key (scanned Bengali PDFs through vision), notify; plus one-off site search | new module M14 | `watch/` package (`WatchEngine`, `WatchWorker`), agent tools `watch_add`, `watch_list`, `watch_remove`, `watch_check_now`, `search_site`. DB version 2 with a migration that keeps all existing data. https sites only; background checks at best every 15 minutes (Android WorkManager). |

| More AI providers: DeepSeek and GitHub Models (the models behind GitHub Copilot's platform, via a GitHub token) | LLM router | `ProviderType.DEEPSEEK`, `ProviderType.GITHUB`; GitHub Models is marked experimental. There is no public API for the Copilot chat product itself, and Microsoft's own route is Azure OpenAI. |
| Bengali language polish for generated documents (spelling, danda spacing, one style per document, mixed sadhu/cholit report) and office-letter commands `/notice`, `/application`, `/letter`, `/order` | M4 Document Studio | `BengaliLang`, ideas from the owner's Python Bengali office document agent. Word-boundary rules were rebuilt for Bengali; tone rewriting was left out on purpose. |
| Voice listens continuously (restarts itself after pauses) and reads the whole answer aloud in chunks | M12 Voice | `VoiceInput`, `SpeechText.chunks`. |

| Watch transparency: every check writes a plain-language log line (pages read, links found, new items, or the exact failure reason); "diagnose" (dry run) and "test" (real newest file, real notification) buttons; live progress | M14 | `WatchLog` table (DB version 3, migration keeps data), `WatchEngine.diagnose/testLatest`. |
| Automatic retry when a provider is busy or briefly unreachable (2s, 6s, 12s waits; a timeout only once; bad key or no credit never) | LLM router | `Retry`, status text "আবার চেষ্টা করছি". |
| Cyberpunk neon dark theme, glass cards, glowing orb avatar, opening splash | UI/UX redesign (first step) | `ui/Theme.kt` (all colours in `Neon`), `GlassCard`, `AiAvatar`, `Splash`. |
| 3D bird: flies at launch and while the agent works, stands still when idle; Earth model later | M12 3D | Filament renderer (`GlbHost`). Drop `bird.glb` / `earth.glb` into `app/src/main/assets/models/`; without the file the flat logo is shown. |
| Professional document layout chosen by the agent: alignment (left, center, right, justify) and styles (subject, callout, quote, signature) in PDF, Word and ODT | M4 | `DocLayout`; office-letter commands use it. |

| Claude-style chat management: new chat, all old chats, search through every message, rename/delete, projects with standing instructions | M1 | `ChatHistoryDialog`, `Project`, DB version 4 (migration keeps all data). |
| Files in chat: PDF (first 8 pages as pictures), Word, text/CSV/JSON, photos; `/summary` command | M4/M6 | `AttachmentReader`; images and PDF pages need a vision provider (Gemini, OpenAI, Claude). Text files are saved inside the message so follow-up questions work. |
| Secret guard: passwords, PINs, OTPs and card numbers are held back from AI servers and can be saved as encrypted Vault notes; memory refuses them | M10 | `SecretGuard`, Vault secure notes (`*.note.txt`). |
| Watcher for news and general finds, not only documents: headline mode, Home tab feed, popup for new updates, per-site notification switch, notification permission and test button | M14 | `LinkRules.resolveMode`, `UpdatesFeed`, `HomeHub`, `WatchSite.notify/mode`. |

| Settings reorganised into collapsible groups with one-line summaries and drop-down choices (AI and keys, look and document colour, voice, notifications and updates, security, memory and data, Pro, Google, about) | UI/UX | `SettingsGroup`, `ChoiceDropdown`. |
| News ticker: new finds run right to left in a strip at the top (part of the layout, never covers content), tap opens them, cross dismisses, switch in Settings; no system notification while the app is open | M14/UI | `NewsTicker`, `SahachorApp.inForeground`. The pop-up window is now optional and off by default. |
| Ledger (income and expense): add by hand or by telling the agent, month view, totals, category bars; `/hisab` makes a PDF and Excel report from the real numbers | M8 Finance | `Txn` table (DB version 5), `Money` (whole poisha), tools `add_transaction`, `finance_summary`, `delete_transaction`. |

| Any language: Bengali (source) and English built in; other languages are translated once with the user's own AI key (in batches, saved on the phone, offline afterwards); only the Language row is always English so a wrong choice can be undone; right-to-left layout for Arabic, Urdu, Persian, Hebrew; dates follow the language | UI | `i18n/` package (`Translator`, `TranslationCore`), `ui/I18nText.kt` (the package-level `Text` that translates), `assets/i18n/keys.json` + `en.json`. After adding or changing any Bengali screen text run `python3 tools/gen_i18n.py` and add the English line to `en.json` (a unit test fails otherwise). |
| Green and orange on black theme ("গ্রিন-অরেঞ্জ") with theme-aware glow colours | UI | `groveScheme`, `AppPalette`. |
| Role and tone of voice (personal assistant, corporate analyst, project manager, executive assistant, HR advisor, customer success; professional, friendly, formal; answer length; own standing instructions), cleaner AI answers with real Markdown formatting, raw tool errors never shown | M1 | `Persona`, `ReplyGuard`, `MarkdownText`. |

| Accounts v2: several books (personal, a shop, ...) each with a starting cash; eight entry kinds (income, expense, lend, borrow, collect, repay, credit sale, credit purchase); cash book with running balance; profit and loss; who owes whom; the agent records a whole day from one message; one-tap professional PDF and Excel monthly reports built from the real entries (header, summary cards, category bars, weekly chart, dues tables, full day book, insights) | M8 Finance | `finance/Ledger.kt` (`Kinds`, `Ledger.statement`), `FinanceReport.kt`, tools `add_transactions`, `finance_summary`, `list_dues`, `create_book`, `finance_report`; DB version 6. See `docs/ACCOUNTS.md`. |
| Role, tone and answer length have an Auto choice (the agent picks); voice language follows the app language unless a different one is chosen; tool calls written with escaped quotes now run instead of being printed | M1/M12 | `Persona`, `Languages.voiceTag`, `ToolCallParser`. |

| Home screen: the LIFE EASY / Sahachor hologram video loops on top (16:9, plays only while visible), the chat below it; the hero closes while typing or waiting; chips for tasks, updates and cash; or the user's own photo as a cyan hologram portrait | M12 | `VideoHero.kt`, `HomeHero.kt`, `hero/FaceCrop.kt`; see `docs/HERO.md`. |
| Obsidian-emerald glass look (default theme): near-black green with emerald and cyan glow, frosted cards, pill tabs with glowing active state, a floating translucent bottom dock, crisper type | M12 | `obsidianScheme`, `GlassCard`, `PillTab`, `GlassDock` in `ui/Theme.kt`. |
| Chat polish: suggestion chips on an empty chat, copy and share under answers, rounded composer with attach, mic and a round send button | M1 | `ChatScreen`. |
| Documents v2: PDF with a dark title band (logo, tag, date), summary cards, bar comparisons, dark table headers with a highlighted total row and "page n / total"; Word and ODT get the cards and bars as tables | M4 | `PdfWriter`, `Block.Stats`, `Block.Bars`, `flatten()`. |
| Common questions (this month's accounts, today's tasks, watched sites) are answered from data the app fetches first | M1 | `IntentHints`. |

## Planned UI/UX redesign (first step done: see the rows above)
Direction from the owner: a Cyberpunk-inspired neon dark UI with glassmorphism and a glowing orb AI avatar, plus a Planet Earth `.glb` 3D model that the owner will supply. All current screens (`ui/` package) are temporary. When the redesign starts: put colours, shapes and glass effects in one theme layer first, then restyle screen by screen; the orb replaces the bird/cube in `ThinkingIndicator`; the `.glb` goes through a model viewer (three.js in a web view or a native renderer).

Next in the blueprint: the UI/UX redesign, 3D model viewer, native Google Docs editing, optional Telegram alerts for the watcher.
