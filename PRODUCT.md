# PRODUCT.md — أدوات PDF (PDF Tools Studio)

## Product Truth
- **Platform:** Native Android (Kotlin, AndroidX Views + Material 3 DayNight, minSdk 24, targetSdk 34).
- **Language & Script:** Arabic-first (`RTL` enforced across all activities and dialogs).
- **Offline Privacy:** 100% on-device PDF rendering (`PdfRenderer`) and PDF manipulation (`PdfBox-Android`). Zero cloud uploads or accounts.
- **Impeccable Surface Mode:** `Operate` — task completion, scanability, ergonomic thumb zones, and unmistakable state feedback take priority while bold editorial contrast delivers a distinct studio identity.

## Core User Workflows
1. **فتح وعرض (`ViewerActivity`):** Open PDF files (directly or via Android `ACTION_VIEW`), zoom 100%–300%, search embedded text with page snippets, jump to page, and hand off directly to Editor or Page Organizer.
2. **تعليقات وتحرير (`EditorActivity`):** Draw with pen, highlight text, place styled text notes, drag-move items, erase, insert gallery images, draw finger signatures, undo, and flatten edits into a new PDF.
3. **دمج ملفات (`MergeActivity`):** Pick multiple PDFs, reorder or remove items in a clear queue, and merge into a single output document.
4. **قص وتقسيم (`SplitActivity`):** Extract specific page ranges (supporting Arabic-Indic digits) into a single PDF, or batch-split every N pages into a chosen folder.
5. **تنظيم الصفحات (`PagesActivity`):** Visual 3-column page grid to multi-select, rotate 90° increments, reorder before/after, delete, and save as a new PDF.
