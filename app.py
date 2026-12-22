from flask import Flask, jsonify

app = Flask(__name__)

@app.route("/", defaults={"path": ""}, methods=["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"])
@app.route("/<path:path>", methods=["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"])
def retired_service(path):
    response = jsonify({
        "error": "PageForge hosted services have been retired.",
        "message": "Use on-device OCR or configure your own provider in the PageForge app."
    })
    response.status_code = 410
    response.headers["Cache-Control"] = "no-store"
    response.headers["X-Content-Type-Options"] = "nosniff"
    return response
