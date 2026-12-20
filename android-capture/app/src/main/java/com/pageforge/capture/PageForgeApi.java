package com.pageforge.capture;

/** Built-in HTTPS endpoint for the hosted PageForge AI service. */
public final class PageForgeApi {
    private PageForgeApi() {}
    public static final String BASE_URL = "https://page-forge-woad.vercel.app";
    public static final String OCR_URL = OCR_SPACE_URL + "/api/v1/ocr";
    public static final String OCR_BATCH_URL = OCR_SPACE_URL + "/api/v1/ocr/batch";
    public static final String OCR_SPACE_URL = "https://pageforge-ocr.gfff52294.workers.dev";
    public static final String OCR_BACKUP_URL = OCR_SPACE_URL + "/backup";
    public static final String CHAT_URL = BASE_URL + "/api/v1/chat";
    public static final String HEALTH_URL = BASE_URL + "/api/health";
}
