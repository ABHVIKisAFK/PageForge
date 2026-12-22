# PageForge troubleshooting

## A document does not appear in Saved files

- Check that the export or capture completed.
- Open the Saved files screen again after the job finishes.
- Confirm that PageForge has the Android permissions required for the selected workflow.
- Use Android's file manager to check the PageForge folders under Documents or Pictures.

## OCR returns blank or incomplete text

- Use a sharper, well-lit image with the page fully visible.
- Check that the selected document is not password-protected or damaged.
- Printed text is generally recognised more reliably than handwriting.
- Review the extracted text before exporting, especially when the page contains columns, equations or tables.

## OCR pauses or appears stuck

- Keep PageForge open until the background OCR notification confirms that the job is running.
- Check the notification for progress or a retry message.
- If a provider temporarily limits requests, allow the retry period to finish.
- Use Stop only when you intend to cancel the current job.

## Viewer capture does not scroll

- Confirm that the PageForge accessibility service is enabled in Android settings.
- Confirm that the floating controls are allowed to appear over other apps.
- Start capture yourself and accept Android's screen-capture prompt.
- Some document viewers do not report scroll events. In that case, continue manually where appropriate or use a local PDF instead.
- Secure windows may be blank and cannot be captured.

## The floating controls are missing

Check the display-over-other-apps permission and restart the capture setup from PageForge. Android may stop a foreground service if the system is under heavy resource pressure.

## An online AI or OCR provider cannot connect

- Check the internet connection and the provider's service status.
- Confirm that the correct provider is selected in Settings → API keys.
- Check that the provider key, endpoint and model are correct.
- Review the provider's own usage limits and account quota.
- On-device OCR remains available without an online provider.
- Never share API keys in screenshots or support messages.

## Exported PDF does not look like the original

A reconstructed PDF is designed around recognised text and readable layout. It may not reproduce every detail of the source page. Use the image-preserving conversion workflow when preserving the visual appearance of each page is more important than selectable text.

## Storage is running low

Large PDFs and high-resolution page images can use substantial storage. Remove unneeded intermediate images or exports using Android's file manager after confirming that you no longer need them.
