# Claude Design canvases (Step 3)

Each direction has its own canvas, so they don't drift toward each other. All three are private to Daivik.

| Direction | Canvas | Slug |
|---|---|---|
| A Shelf | https://claude.ai/artifact/8rmuwiHEgPN8BcYMc94kAr | 3fa31806-f1ed-4d24-aabd-068ca45a109f |
| B Signboard | https://claude.ai/artifact/VmpK7AiELmoApygsAtbaRz | e901c3f9-7a34-4bc0-9f0b-3448de2db16d |
| C Control room | https://claude.ai/artifact/NsJHsE5XLiuggReftHH8Y7 | b115c195-9ce7-48cd-afd7-841b377b9168 |

- **Source of the artboards:** each canvas's files are kept in `directions/<X>/canvas/project/`.
- **PNG exports:** `node design/v2/tools/render.mjs <X>` renders the same files with headless Chrome into `directions/<X>/`.
- **Pack images:** `directions/<X>/blobs.json` maps each canvas upload to its file in `assets/packs/`.
