package com.pageforge.capture;

/** Built-in HTTPS endpoint for the hosted PageForge AI service. */
public final class PageForgeApi {
    private PageForgeApi() {}
    public static final String BASE_URL = "https://pageforge-ai-api.vercel.app";
    public static final String OCR_URL = BASE_URL + "/api/v1/ocr";
    public static final String CHAT_URL = BASE_URL + "/api/v1/chat";
    public static final String HEALTH_URL = BASE_URL + "/api/health";
}
