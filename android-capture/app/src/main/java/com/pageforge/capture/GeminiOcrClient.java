package com.pageforge.capture;

import android.content.Context;
import android.graphics.Bitmap;

import com.google.firebase.FirebaseApp;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeBackend;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/** Cloud-only OCR. This class never calls ML Kit, Groq, or another OCR provider. */
public final class GeminiOcrClient {
    private static final String MODEL_NAME = "gemini-4-hydrogen";
    private static final long REQUEST_TIMEOUT_SECONDS = 100L;

    private GeminiOcrClient() {}

    public static String transcribe(Context context, Bitmap page) throws Exception {
        if (FirebaseApp.getApps(context).isEmpty()) {
            throw new IllegalStateException(
                "Gemini is not connected yet. Add your Firebase google-services.json and enable Firebase AI Logic."
            );
        }
        if (page == null || page.isRecycled()) {
            throw new IllegalArgumentException("The page image is unavailable.");
        }

        GenerativeModel generativeModel = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel(MODEL_NAME);
        GenerativeModelFutures model = GenerativeModelFutures.from(generativeModel);

        String instructions =
            "You are PageForge's visual OCR engine. Transcribe the supplied page exactly. " +
            "Read every printed and handwritten word, including cursive writing, marginal notes, " +
            "headers, footnotes, captions, diagram labels, tables, answer choices and equations. " +
            "Preserve reading order, paragraph breaks, list numbering, punctuation and symbols. " +
            "For mathematics preserve fractions, roots, exponents, subscripts, superscripts and operators. " +
            "Do not summarize, solve, explain, rewrite, autocorrect or invent text. " +
            "Keep handwriting in its original logical position. Mark only genuinely unreadable spans as [unclear]. " +
            "Return only the transcription, using Markdown structure where it reflects the page.";

        Content prompt = new Content.Builder()
                .addImage(page)
                .addText(instructions + " Transcribe this complete page from top to bottom.")
                .build();

        try {
            GenerateContentResponse response = model.generateContent(prompt)
                    .get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            String text = response == null ? null : response.getText();
            if (text == null || text.trim().isEmpty()) {
                throw new IllegalStateException("Gemini returned an empty transcription.");
            }
            return text.trim();
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            String message = cause == null ? error.getMessage() : cause.getMessage();
            throw new IllegalStateException(
                    "Gemini OCR request failed" + (message == null ? "." : ": " + message), cause);
        }
    }
}
