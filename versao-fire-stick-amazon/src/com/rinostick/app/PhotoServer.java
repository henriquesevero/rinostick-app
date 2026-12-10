package com.rinostick.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Servidor mínimo para enviar fotos do celular/computador para a TV, pela
 * rede local. Só fica ligado enquanto a tela "Enviar fotos" está aberta em
 * Ajustes. O endereço leva um código aleatório (http://IP:porta/código), para
 * que outros aparelhos da rede não achem a página por acaso.
 *
 * O navegador reduz cada foto para JPEG (até 2560 px) antes de enviar — assim
 * também funciona com HEIC do iPhone, que a TV talvez não saiba abrir.
 */
final class PhotoServer {

    static final long MAX_BODY = 20L * 1024 * 1024;

    final Context ctx;
    final String token;
    final Runnable onChange;
    ServerSocket server;
    Thread thread;
    volatile boolean running;
    int port;

    PhotoServer(Context c, Runnable onChange) {
        this.ctx = c.getApplicationContext();
        this.onChange = onChange;
        String abc = "abcdefghjkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(abc.charAt(r.nextInt(abc.length())));
        token = sb.toString();
    }

    /** Liga na primeira porta livre entre 8080 e 8089. Devolve o endereço ou null. */
    String start() {
        String ip = Device.localIp();
        if (ip == null) return null;
        for (int p = 8080; p < 8090; p++) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(p));
                server = s;
                port = p;
                break;
            } catch (Exception ignored) { }
        }
        if (server == null) return null;
        running = true;
        thread = new Thread(this::loop, "PhotoServer");
        thread.start();
        return "http://" + ip + (port == 80 ? "" : ":" + port) + "/" + token;
    }

    void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
    }

    void loop() {
        while (running) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(30000);
                handle(s);
            } catch (Exception ignored) {
                // conexão quebrada ou servidor fechado: segue (ou sai, se parou)
            }
        }
    }

    // ------------------------------------------------------------------ HTTP

    void handle(Socket s) throws Exception {
        InputStream in = s.getInputStream();
        OutputStream out = s.getOutputStream();
        String line = readLine(in);
        if (line == null) return;
        String[] parts = line.split(" ");
        if (parts.length < 2) return;
        String method = parts[0], path = parts[1];
        Map<String, String> headers = new HashMap<>();
        String h;
        while ((h = readLine(in)) != null && !h.isEmpty()) {
            int i = h.indexOf(':');
            if (i > 0) headers.put(h.substring(0, i).trim().toLowerCase(Locale.ROOT), h.substring(i + 1).trim());
        }

        String base = "/" + token;
        if (!path.equals(base) && !path.startsWith(base + "/")) {
            send(out, 404, "text/plain; charset=utf-8", "Página não encontrada. Use o endereço que aparece na TV.".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String sub = path.substring(base.length());

        if ("GET".equals(method) && (sub.isEmpty() || sub.equals("/"))) {
            send(out, 200, "text/html; charset=utf-8", page().getBytes(StandardCharsets.UTF_8));
        } else if ("GET".equals(method) && sub.equals("/list")) {
            StringBuilder j = new StringBuilder("[");
            List<File> fs = Photos.mine(ctx);
            for (int i = 0; i < fs.size(); i++) {
                if (i > 0) j.append(',');
                j.append('"').append(fs.get(i).getName()).append('"');
            }
            send(out, 200, "application/json", j.append(']').toString().getBytes(StandardCharsets.UTF_8));
        } else if ("GET".equals(method) && sub.startsWith("/img/")) {
            File f = photo(sub.substring(5));
            if (f == null) { send(out, 404, "text/plain", new byte[0]); return; }
            sendFile(out, f);
        } else if ("POST".equals(method) && sub.equals("/upload")) {
            long len = parseLong(headers.get("content-length"));
            if (len <= 0 || len > MAX_BODY) { drain(in, len); send(out, 413, "text/plain; charset=utf-8", "Foto grande demais".getBytes(StandardCharsets.UTF_8)); return; }
            File tmp = new File(ctx.getCacheDir(), "upload.tmp");
            try (FileOutputStream fo = new FileOutputStream(tmp)) {
                byte[] buf = new byte[64 * 1024];
                long left = len;
                while (left > 0) {
                    int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n < 0) break;
                    fo.write(buf, 0, n);
                    left -= n;
                }
                if (left > 0) { tmp.delete(); return; }
            }
            String name = Photos.save(ctx, tmp);
            if (name == null) { send(out, 415, "text/plain; charset=utf-8", "Não é uma imagem".getBytes(StandardCharsets.UTF_8)); return; }
            send(out, 200, "text/plain", name.getBytes(StandardCharsets.UTF_8));
            if (onChange != null) onChange.run();
        } else if ("POST".equals(method) && sub.startsWith("/delete/")) {
            File f = photo(sub.substring(8));
            if (f != null) f.delete();
            send(out, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8));
            if (onChange != null) onChange.run();
        } else {
            send(out, 404, "text/plain", new byte[0]);
        }
    }

    /** Só nomes gerados por nós (números + .jpg), para não sair da pasta. */
    File photo(String name) {
        if (!name.matches("[0-9]{1,20}\\.jpg")) return null;
        File f = new File(Photos.dir(ctx), name);
        return f.exists() ? f : null;
    }

    static long parseLong(String v) {
        try { return v == null ? -1 : Long.parseLong(v); } catch (Exception e) { return -1; }
    }

    static void drain(InputStream in, long len) {
        try { if (len > 0) in.skip(Math.min(len, MAX_BODY)); } catch (Exception ignored) { }
    }

    static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) return null;
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    static void send(OutputStream out, int code, String type, byte[] body) throws Exception {
        String head = "HTTP/1.1 " + code + " OK\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    static void sendFile(OutputStream out, File f) throws Exception {
        String head = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: " + f.length()
                + "\r\nCache-Control: max-age=3600\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        try (FileInputStream fi = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = fi.read(buf)) > 0) out.write(buf, 0, n);
        }
        out.flush();
    }

    // ------------------------------------------------------------------ página

    static String page() {
        return "<!DOCTYPE html><html lang=pt-BR><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>RinoStick — fotos do protetor de tela</title><style>"
                + "body{margin:0;font-family:-apple-system,system-ui,sans-serif;background:#f2f2f7;color:#1c1c1e}"
                + "main{max-width:720px;margin:0 auto;padding:28px 20px 60px}"
                + "h1{font-size:28px;margin:0 0 6px}p{color:#6e6e73;margin:0 0 22px;line-height:1.45}"
                + "label.btn{display:block;text-align:center;background:#0a84ff;color:#fff;font-weight:600;font-size:18px;"
                + "padding:16px;border-radius:14px;cursor:pointer}input{display:none}"
                + "#status{margin:14px 2px;color:#6e6e73;min-height:20px}"
                + "#grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:10px}"
                + ".ph{position:relative;aspect-ratio:16/9;border-radius:10px;overflow:hidden;background:#ddd}"
                + ".ph img{width:100%;height:100%;object-fit:cover;display:block}"
                + ".ph button{position:absolute;top:6px;right:6px;border:0;border-radius:14px;width:28px;height:28px;"
                + "background:rgba(0,0,0,.6);color:#fff;font-size:15px;cursor:pointer}"
                + "</style></head><body><main>"
                + "<h1>Fotos do protetor de tela</h1>"
                + "<p>Escolha fotos para aparecerem na TV quando ela ficar parada. Fotos na horizontal ficam melhores; "
                + "as verticais são cortadas no meio. Mantenha a tela \"Enviar fotos\" aberta na TV enquanto envia.</p>"
                + "<label class=btn>Escolher fotos<input id=f type=file accept='image/*' multiple></label>"
                + "<div id=status></div><div id=grid></div></main><script>"
                + "const st=document.getElementById('status'),grid=document.getElementById('grid');"
                + "const base=location.pathname.replace(/\\/$/,'');"
                + "async function list(){const r=await fetch(base+'/list');const a=await r.json();grid.innerHTML='';"
                + "a.reverse().forEach(n=>{const d=document.createElement('div');d.className='ph';"
                + "d.innerHTML='<img loading=lazy src=\"'+base+'/img/'+n+'\"><button title=Apagar>✕</button>';"
                + "d.querySelector('button').onclick=async()=>{if(!confirm('Apagar esta foto da TV?'))return;"
                + "await fetch(base+'/delete/'+n,{method:'POST'});list();};grid.appendChild(d);});"
                + "if(!a.length)grid.innerHTML='<p>Nenhuma foto enviada ainda.</p>';}"
                + "function toJpeg(file){return new Promise((ok,err)=>{const u=URL.createObjectURL(file),im=new Image();"
                + "im.onload=()=>{const k=Math.min(1,2560/Math.max(im.naturalWidth,im.naturalHeight));"
                + "const c=document.createElement('canvas');c.width=Math.round(im.naturalWidth*k);c.height=Math.round(im.naturalHeight*k);"
                + "c.getContext('2d').drawImage(im,0,0,c.width,c.height);URL.revokeObjectURL(u);"
                + "c.toBlob(b=>b?ok(b):err(),'image/jpeg',0.86);};im.onerror=()=>{URL.revokeObjectURL(u);err();};im.src=u;});}"
                + "document.getElementById('f').onchange=async e=>{const fs=[...e.target.files];let ok=0,bad=0;"
                + "for(let i=0;i<fs.length;i++){st.textContent='Enviando '+(i+1)+' de '+fs.length+'…';"
                + "try{const b=await toJpeg(fs[i]);const r=await fetch(base+'/upload',{method:'POST',body:b,headers:{'Content-Type':'image/jpeg'}});"
                + "if(r.ok)ok++;else bad++;}catch(x){bad++;}}"
                + "st.textContent=ok+(ok==1?' foto enviada':' fotos enviadas')+(bad?' · '+bad+' não deu certo':'')+'.';"
                + "e.target.value='';list();};"
                + "list();</script></body></html>";
    }
}
