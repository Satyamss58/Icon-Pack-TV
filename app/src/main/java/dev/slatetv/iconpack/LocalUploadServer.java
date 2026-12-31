package dev.slatetv.iconpack;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Lightweight zero-dependency local Wi-Fi HTTP server for uploading custom
 * icons/banners and restoring backups directly from a phone browser via QR code.
 */
public final class LocalUploadServer {

    private static final int MAX_UPLOAD_BYTES = 10 * 1024 * 1024; // 10 MB safety cap

    public interface Callback {
        void onImageUploaded(AppStore.CustomAsset asset, String targetPkg);
        void onBackupRestored(BackupManager.RestoreResult result);
    }

    private final Context context;
    private final AppStore store;
    private final BackupManager backupManager;
    private final Callback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final String pin;
    private final String defaultMode;
    private final String defaultPkg;
    private final String defaultAppName;

    private volatile boolean running;
    private ServerSocket serverSocket;
    private int port;

    public LocalUploadServer(Context context, AppStore store, BackupManager backupManager,
                             String defaultMode, String defaultPkg, String defaultAppName,
                             Callback callback) {
        this.context = context.getApplicationContext();
        this.store = store;
        this.backupManager = backupManager;
        this.defaultMode = defaultMode != null ? defaultMode : AppStore.TYPE_ICON;
        this.defaultPkg = defaultPkg != null ? defaultPkg : "";
        this.defaultAppName = defaultAppName != null ? defaultAppName : "";
        this.callback = callback;
        this.pin = String.format("%04d", 1000 + new SecureRandom().nextInt(9000));
    }

    public String getPin() {
        return pin;
    }

    public int getPort() {
        return port;
    }

    public String getUploadUrl() {
        return "http://" + getLocalIpAddress() + ":" + port + "/?pin=" + pin;
    }

    public String getDisplayAddress() {
        return "http://" + getLocalIpAddress() + ":" + port;
    }

    public void start() throws IOException {
        if (running) return;
        try {
            serverSocket = new ServerSocket(8765);
        } catch (IOException busy) {
            serverSocket = new ServerSocket(0);
        }
        port = serverSocket.getLocalPort();
        running = true;

        Thread acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket client = serverSocket.accept();
                    new Thread(() -> handleClient(client), "SlateUploadClient").start();
                } catch (IOException e) {
                    if (running) e.printStackTrace();
                }
            }
        }, "SlateUploadServer");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket;
             InputStream in = new BufferedInputStream(s.getInputStream());
             OutputStream out = s.getOutputStream()) {
            s.setSoTimeout(30000);

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String fullTarget = parts[1];

            Map<String, String> headers = new HashMap<>();
            String hLine;
            while ((hLine = readLine(in)) != null && !hLine.isEmpty()) {
                int idx = hLine.indexOf(':');
                if (idx > 0) {
                    headers.put(hLine.substring(0, idx).trim().toLowerCase(),
                            hLine.substring(idx + 1).trim());
                }
            }

            String path = fullTarget;
            String query = "";
            int qIdx = fullTarget.indexOf('?');
            if (qIdx >= 0) {
                path = fullTarget.substring(0, qIdx);
                query = fullTarget.substring(qIdx + 1);
            }
            Map<String, String> params = parseQuery(query);

            if ("GET".equals(method) && "/".equals(path)) {
                sendResponse(out, 200, "text/html; charset=utf-8",
                        buildPhoneHtml(params.get("pin")).getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (!pin.equals(params.get("pin"))) {
                sendResponse(out, 403, "application/json",
                        "{\"ok\":false,\"error\":\"Invalid PIN. Rescan the QR code on your TV.\"}".getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("GET".equals(method) && "/backup".equals(path)) {
                byte[] zip = backupManager.buildBackupZipBytes();
                String extra = "Content-Disposition: attachment; filename=\"slate-tv-backup.zip\"\r\n";
                sendResponse(out, 200, "application/zip", zip, extra);
                return;
            }

            if ("POST".equals(method) && "/upload".equals(path)) {
                byte[] body = readBody(in, headers);
                if (body == null || body.length == 0) {
                    sendResponse(out, 400, "application/json",
                            "{\"ok\":false,\"error\":\"Empty file\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                String type = AppStore.TYPE_BANNER.equals(params.get("type"))
                        ? AppStore.TYPE_BANNER : AppStore.TYPE_ICON;
                String label = params.getOrDefault("name", "");
                String pkg = params.getOrDefault("pkg", "");
                AppStore.SaveResult res = store.saveCustomImageDetailed(body, type, label, pkg);
                if (!res.ok) {
                    int errCode = res.conflict ? 409 : 400;
                    String errJson = "{\"ok\":false,\"conflict\":" + res.conflict
                            + ",\"error\":\"" + escapeJson(res.error) + "\"}";
                    sendResponse(out, errCode, "application/json", errJson.getBytes(StandardCharsets.UTF_8));
                    return;
                }
                AppStore.CustomAsset asset = res.asset;
                if (callback != null) {
                    mainHandler.post(() -> callback.onImageUploaded(asset, pkg));
                }
                String sub = AppStore.TYPE_BANNER.equals(type) ? "banners" : "icons";
                String savedPath = res.downloadsPath != null
                        ? res.downloadsPath
                        : ("Downloads/SlateTVIcons/" + sub + "/" + asset.fileName);
                String json = "{\"ok\":true,\"id\":\"" + escapeJson(asset.id)
                        + "\",\"name\":\"" + escapeJson(asset.displayName)
                        + "\",\"fileName\":\"" + escapeJson(asset.fileName)
                        + "\",\"path\":\"" + escapeJson(savedPath)
                        + "\",\"type\":\"" + type + "\"}";
                sendResponse(out, 200, "application/json", json.getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("POST".equals(method) && "/restore".equals(path)) {
                byte[] body = readBody(in, headers);
                if (body == null || body.length == 0) {
                    sendResponse(out, 400, "application/json",
                            "{\"ok\":false,\"error\":\"Empty backup file\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                BackupManager.RestoreResult res = backupManager.restoreFromZipBytes(body);
                if (callback != null) {
                    mainHandler.post(() -> callback.onBackupRestored(res));
                }
                String json = "{\"ok\":" + res.ok + ",\"message\":\"" + escapeJson(res.message) + "\"}";
                sendResponse(out, res.ok ? 200 : 400, "application/json", json.getBytes(StandardCharsets.UTF_8));
                return;
            }

            sendResponse(out, 404, "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    private byte[] readBody(InputStream in, Map<String, String> headers) throws IOException {
        int contentLen = 0;
        String cl = headers.get("content-length");
        if (cl != null) {
            contentLen = Integer.parseInt(cl);
        }
        if (contentLen <= 0 || contentLen > MAX_UPLOAD_BYTES) return null;
        byte[] buf = new byte[contentLen];
        int read = 0;
        while (read < contentLen) {
            int n = in.read(buf, read, contentLen - read);
            if (n < 0) break;
            read += n;
        }
        if (read != contentLen) return null;
        return buf;
    }

    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') bos.write(b);
            if (bos.size() > 8192) break;
        }
        if (b == -1 && bos.size() == 0) return null;
        return bos.toString(StandardCharsets.UTF_8.name());
    }

    private Map<String, String> parseQuery(String q) {
        Map<String, String> map = new HashMap<>();
        if (q == null || q.isEmpty()) return map;
        for (String pair : q.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, idx), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8");
                    map.put(k, v);
                } catch (Exception ignored) {
                }
            }
        }
        return map;
    }

    private void sendResponse(OutputStream out, int code, String contentType, byte[] body) throws IOException {
        sendResponse(out, code, contentType, body, "");
    }

    private void sendResponse(OutputStream out, int code, String contentType, byte[] body, String extraHeaders) throws IOException {
        String status = code == 200 ? "OK" : (code == 403 ? "Forbidden" : (code == 404 ? "Not Found" : (code == 409 ? "Conflict" : "Bad Request")));
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n"
                + extraHeaders
                + "\r\n";
        out.write(hdr.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String getLocalIpAddress() {
        try {
            WifiManager wm = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                int ip = wm.getConnectionInfo().getIpAddress();
                if (ip != 0) {
                    return String.format("%d.%d.%d.%d",
                            (ip & 0xff), (ip >> 8 & 0xff), (ip >> 16 & 0xff), (ip >> 24 & 0xff));
                }
            }
        } catch (Exception ignored) {
        }
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "127.0.0.1";
    }

    private String buildPhoneHtml(String prefillPin) {
        String safePin = prefillPin != null && prefillPin.equals(pin) ? pin : "";
        String iconSel = AppStore.TYPE_ICON.equals(defaultMode) ? "selected" : "";
        String bannerSel = AppStore.TYPE_BANNER.equals(defaultMode) ? "selected" : "";
        String targetNote = !defaultAppName.isEmpty()
                ? "<div class='pill'>Target app: <strong>" + escapeHtml(defaultAppName) + "</strong></div>"
                : "";

        return "<!DOCTYPE html><html lang='en'><head><meta charset='UTF-8'/>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'/>"
                + "<title>Slate TV — Upload Icon / Banner</title>"
                + "<style>"
                + "body{margin:0;padding:20px;background:#0F141D;color:#F1F5F9;font-family:system-ui,-apple-system,sans-serif;}"
                + ".card{max-width:440px;margin:0 auto;background:#141821;border:1px solid #2A3244;border-radius:18px;padding:22px;}"
                + "h1{margin:0 0 4px;font-size:20px;} .sub{color:#8B95A8;font-size:13px;margin-bottom:18px;}"
                + ".pill{background:#1C2230;border:1px solid #2A3244;border-radius:10px;padding:8px 12px;font-size:13px;margin-bottom:14px;}"
                + "label{display:block;font-size:12px;color:#8B95A8;margin:12px 0 6px;font-weight:600;text-transform:uppercase;letter-spacing:.04em;}"
                + "input[type=text],input[type=password],select{width:100%;box-sizing:border-box;padding:11px 12px;border-radius:10px;background:#0F141D;border:1px solid #2A3244;color:#F1F5F9;font-size:15px;}"
                + ".drop{margin-top:10px;border:2px dashed #38BDF8;border-radius:14px;padding:24px 16px;text-align:center;background:#101824;cursor:pointer;}"
                + ".drop img{max-width:100%;max-height:160px;border-radius:10px;margin-top:10px;}"
                + ".btn{width:100%;margin-top:18px;padding:13px;border:none;border-radius:12px;background:#38BDF8;color:#0B111A;font-size:16px;font-weight:700;cursor:pointer;}"
                + ".btn:disabled{opacity:.5;}"
                + ".btn2{width:100%;margin-top:10px;padding:11px;border:1px solid #2A3244;border-radius:12px;background:#1C2230;color:#F1F5F9;font-size:14px;font-weight:600;cursor:pointer;}"
                + "#status{margin-top:14px;font-size:14px;text-align:center;min-height:20px;}"
                + ".ok{color:#4ADE80;} .err{color:#F87171;} hr{border:none;border-top:1px solid #2A3244;margin:20px 0;}"
                + "</style></head><body><div class='card'>"
                + "<h1>Slate TV Uploader</h1><div class='sub'>Send an icon or banner straight to your TV over local Wi-Fi</div>"
                + targetNote
                + "<label>TV PIN</label><input id='pin' type='text' inputmode='numeric' maxlength='4' placeholder='4-digit PIN shown on TV' value='" + escapeHtml(safePin) + "'/>"
                + "<label>Asset Type</label><select id='type'><option value='icon' " + iconSel + ">Square Icon (1:1 · 512×512)</option><option value='banner' " + bannerSel + ">Wide Banner (16:9 · 640×360)</option></select>"
                + "<label>Image Name (required · must be unique)</label><input id='name' type='text' required placeholder='e.g. Netflix' value='" + escapeHtml(defaultAppName) + "'/>"
                + "<label>Target Package (optional)</label><input id='pkg' type='text' placeholder='e.g. com.google.android.youtube.tv' value='" + escapeHtml(defaultPkg) + "'/>"
                + "<div class='drop' onclick=\"document.getElementById('file').click()\">"
                + "<div id='dropText'>Tap to select image (PNG / JPG / WebP)</div>"
                + "<img id='preview' style='display:none'/>"
                + "<input id='file' type='file' accept='image/*' style='display:none' onchange='onFile(this)'/></div>"
                + "<button id='uploadBtn' class='btn' onclick='uploadImg()'>Upload to TV</button>"
                + "<div id='status'></div>"
                + "<hr/><div class='sub' style='margin-bottom:8px'>Backup &amp; Restore</div>"
                + "<button class='btn2' onclick='downloadBackup()'>Download Backup ZIP</button>"
                + "<button class='btn2' onclick=\"document.getElementById('zipFile').click()\">Restore Backup ZIP</button>"
                + "<input id='zipFile' type='file' accept='.zip,application/zip' style='display:none' onchange='restoreZip(this)'/>"
                + "</div><script>"
                + "let selFile=null;"
                + "function onFile(el){selFile=el.files[0];if(!selFile)return;document.getElementById('dropText').textContent=selFile.name;"
                + "const nm=document.getElementById('name');if(!nm.value.trim()){nm.value=selFile.name.replace(/\\.[^/.]+$/,'').trim();}"
                + "const r=new FileReader();r.onload=e=>{const im=document.getElementById('preview');im.src=e.target.result;im.style.display='inline-block';};r.readAsDataURL(selFile);}"
                + "function setSt(msg,cls){const s=document.getElementById('status');s.className=cls||'';s.textContent=msg;}"
                + "async function uploadImg(){const pin=document.getElementById('pin').value.trim();if(!pin){setSt('Enter the 4-digit PIN from your TV','err');return;}"
                + "const imgName=document.getElementById('name').value.trim();"
                + "if(!imgName){setSt('Please enter a unique name for this image (e.g. Netflix)','err');document.getElementById('name').focus();return;}"
                + "if(!selFile){setSt('Select an image first','err');return;}"
                + "const btn=document.getElementById('uploadBtn');btn.disabled=true;setSt('Uploading to TV...','');"
                + "const q='?pin='+encodeURIComponent(pin)+'&type='+encodeURIComponent(document.getElementById('type').value)"
                + "+'&name='+encodeURIComponent(imgName)"
                + "+'&pkg='+encodeURIComponent(document.getElementById('pkg').value.trim());"
                + "try{const resp=await fetch('/upload'+q,{method:'POST',headers:{'Content-Type':selFile.type||'application/octet-stream'},body:selFile});"
                + "const data=await resp.json();if(data.ok){setSt('Saved \"'+data.fileName+'\" to '+data.path,'ok');}else{setSt(data.error||'Upload failed','err');}}"
                + "catch(e){setSt('Connection failed — check same Wi-Fi','err');}btn.disabled=false;}"
                + "function downloadBackup(){const pin=document.getElementById('pin').value.trim();if(!pin){setSt('Enter PIN first','err');return;}location.href='/backup?pin='+encodeURIComponent(pin);}"
                + "async function restoreZip(el){const f=el.files[0];if(!f)return;const pin=document.getElementById('pin').value.trim();if(!pin){setSt('Enter PIN first','err');return;}"
                + "setSt('Restoring backup...','');try{const resp=await fetch('/restore?pin='+encodeURIComponent(pin),{method:'POST',body:f});"
                + "const data=await resp.json();setSt(data.message||data.error||'Done',data.ok?'ok':'err');}catch(e){setSt('Restore failed','err');}}"
                + "</script></body></html>";
    }
}
