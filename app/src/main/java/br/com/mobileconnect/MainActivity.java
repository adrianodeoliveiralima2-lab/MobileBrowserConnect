package br.com.mobileconnect;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.PixelCopy;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.*;
import android.view.ViewGroup;
import android.text.InputType;
import android.net.Uri;
import org.json.JSONObject;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private WebView web;
    private EditText address;
    private TextView status;
    private Button toggle;
    private Bridge server;
    private volatile String currentUrl = "https://example.com";
    private volatile boolean active = false;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private final java.util.concurrent.atomic.AtomicBoolean capturing = new java.util.concurrent.atomic.AtomicBoolean();
    private static final int PORT = 8765;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12,12,12,0);
        status = new TextView(this); status.setText("Conexão desligada. Use apenas rede própria e autorizada.");
        status.setTextIsSelectable(true); root.addView(status);
        toggle = new Button(this); toggle.setText("Iniciar conexão local"); root.addView(toggle);
        toggle.setOnClickListener(v -> { if(server != null) stopBridge(); else chooseNetwork(); });
        LinearLayout bar = new LinearLayout(this);
        address = new EditText(this); address.setSingleLine(true); address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); address.setText(currentUrl);
        bar.addView(address,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        Button go = new Button(this); go.setText("Abrir"); bar.addView(go); go.setOnClickListener(v -> navigate(address.getText().toString())); root.addView(bar);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req){ return !"https".equalsIgnoreCase(req.getUrl().getScheme()); }
            @Override public void onPageFinished(WebView view,String url){ currentUrl=url; address.setText(url); }
        });
        root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1)); setContentView(root); navigate(currentUrl);
    }
    private String readAsset(InputStream in) throws IOException { ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buf=new byte[4096]; int n; while((n=in.read(buf))!=-1)out.write(buf,0,n); return new String(out.toByteArray(),StandardCharsets.UTF_8); }
    private boolean validUrl(String s){ try { URI u=new URI(s); return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null; } catch(Exception ex){ return false; } }
    private void navigate(String value){ String s=value.trim(); if(!s.contains("://"))s="https://"+s; if(validUrl(s)){ web.loadUrl(s); address.setText(s); }else Toast.makeText(this,"Use uma URL HTTPS válida.",Toast.LENGTH_SHORT).show(); }
    private void chooseNetwork(){
        ArrayList<String> options=new ArrayList<>();
        try { for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
            String name=n.getName().toLowerCase(Locale.ROOT);
            if(!n.isUp() || n.isLoopback() || !(name.startsWith("wlan")||name.startsWith("ap")||name.startsWith("swlan")||name.startsWith("rndis")||name.startsWith("usb")||name.startsWith("eth")||name.startsWith("softap")))continue;
            for(InetAddress a:Collections.list(n.getInetAddresses())) if(a instanceof Inet4Address && a.isSiteLocalAddress()) options.add(a.getHostAddress());
        }}catch(Exception ignored){}
        if(options.isEmpty()){ status.setText("Nenhum IP local encontrado. Conecte o Wi-Fi ou uma rede local USB autorizada."); return; }
        new android.app.AlertDialog.Builder(this).setTitle("Escolha o endereço local").setItems(options.toArray(new String[0]),(d,i)->new android.app.AlertDialog.Builder(this).setTitle("Conexão de teste sem criptografia").setMessage("Use somente uma rede privada autorizada. Não acesse contas, senhas ou dados pessoais nesta versão. A transmissão local usa HTTP.").setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",(a,b)->startBridge(options.get(i))).show()).show();
    }
    private void startBridge(String ip){
        byte[] bytes=new byte[24]; random.nextBytes(bytes); String token=android.util.Base64.encodeToString(bytes,android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP);
        try { server=new Bridge(ip,token); server.start(5000,false); active=true; status.setText("Abra no PC (rede privada):\nhttp://"+ip+":"+PORT+"/#"+token+"\nMantenha esta tela aberta."); toggle.setText("Encerrar conexão"); }
        catch(Exception ex){ server=null; active=false; status.setText("Não foi possível iniciar: "+ex.getMessage()); }
    }
    private void stopBridge(){ active=false; Bridge s=server; server=null; if(s!=null)s.stop(); status.setText("Conexão desligada."); toggle.setText("Iniciar conexão local"); }
    @Override protected void onStop(){ super.onStop(); if(server!=null)stopBridge(); }
    @Override protected void onDestroy(){ if(server!=null)stopBridge(); if(web!=null)web.destroy(); super.onDestroy(); }
    private byte[] frame() throws Exception {
        if(!active || !capturing.compareAndSet(false,true))throw new IOException("busy");
        CompletableFuture<Bitmap> f=new CompletableFuture<>();
        main.post(()->{
            if(!active){ f.completeExceptionally(new IOException("closed")); return; }
            try {
                int[] loc=new int[2]; web.getLocationInWindow(loc); int w=web.getWidth(),h=web.getHeight();
                if(w<=0||h<=0)throw new IOException("empty view");
                float scale=Math.min(1f,900f/w); Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),Bitmap.Config.ARGB_8888);
                PixelCopy.request(getWindow(),new Rect(loc[0],loc[1],loc[0]+w,loc[1]+h),b,result->{ if(result==PixelCopy.SUCCESS){ if(!f.complete(b))b.recycle(); }else{ b.recycle(); f.completeExceptionally(new IOException("capture failed")); } },main);
            }catch(Exception ex){f.completeExceptionally(ex);}
        });
        try{ Bitmap b=f.get(3,TimeUnit.SECONDS); try{ByteArrayOutputStream out=new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG,75,out); return out.toByteArray();}finally{b.recycle();} }
        finally{f.cancel(false); capturing.set(false);}
    }
    private void command(JSONObject j){
        String type=j.optString("type");
        main.post(()->{ if(!active)return; switch(type){
            case "navigate": navigate(j.optString("url")); break;
            case "back": if(web.canGoBack())web.goBack(); break;
            case "forward": if(web.canGoForward())web.goForward(); break;
            case "reload": web.reload(); break;
            case "click": {
                double x=j.optDouble("x",-1),y=j.optDouble("y",-1); if(x<0||x>1||y<0||y>1||Double.isNaN(x)||Double.isNaN(y))break;
                float px=(float)(x*web.getWidth()),py=(float)(y*web.getHeight()); long t=android.os.SystemClock.uptimeMillis();
                MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,px,py,0); MotionEvent up=MotionEvent.obtain(t,t+25,MotionEvent.ACTION_UP,px,py,0); web.dispatchTouchEvent(down); web.dispatchTouchEvent(up); down.recycle(); up.recycle(); break;
            }
            case "scroll": web.scrollBy(0,Math.max(-1200,Math.min(1200,j.optInt("dy",0)))); break;
            case "text": {
                String str=j.optString("text"); if(str.length()>1000)break;
                String js="(function(){var e=document.activeElement;if(!e||e.type==='password'||e.type==='file')return;document.execCommand('insertText',false,"+JSONObject.quote(str)+");})()";
                web.evaluateJavascript(js,null); break;
            }
            default: break;
        }});
    }
    private class Bridge extends NanoHTTPD {
        private final String token,host;
        Bridge(String ip,String t){super(ip,PORT);host=ip+":"+PORT;token=t;}
        private Response response(Response.Status st,String type,String body){return secure(newFixedLengthResponse(st,type,body));}
        private Response secure(Response r){r.addHeader("Cache-Control","no-store");r.addHeader("X-Content-Type-Options","nosniff");r.addHeader("X-Frame-Options","DENY");r.addHeader("Referrer-Policy","no-referrer");r.addHeader("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src blob:; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'");return r;}
        @Override public Response serve(IHTTPSession s){
            try{
                if(!active || !host.equalsIgnoreCase(s.getHeaders().get("host")))return response(Response.Status.FORBIDDEN,"text/plain","Forbidden");
                String path=s.getUri(); Method m=s.getMethod();
                if(m==Method.GET && "/".equals(path)){try(InputStream in=getAssets().open("index.html")){return response(Response.Status.OK,"text/html; charset=utf-8",readAsset(in));}}
                if(!token.equals(s.getHeaders().get("x-pair-token")))return response(Response.Status.UNAUTHORIZED,"text/plain","Pairing required");
                if(m==Method.GET && "/state".equals(path))return response(Response.Status.OK,"application/json",new JSONObject().put("url",currentUrl).toString());
                if(m==Method.GET && "/frame".equals(path)){byte[] b=frame();return secure(newFixedLengthResponse(Response.Status.OK,"image/jpeg",new ByteArrayInputStream(b),b.length));}
                if(m==Method.POST && "/command".equals(path)){
                    if(!("http://"+host).equals(s.getHeaders().get("origin")))return response(Response.Status.FORBIDDEN,"text/plain","Origin denied");
                    int len=Integer.parseInt(s.getHeaders().getOrDefault("content-length","0")); if(len<=0||len>8192)return response(Response.Status.BAD_REQUEST,"text/plain","Invalid body");
                    Map<String,String> body=new HashMap<>();s.parseBody(body);command(new JSONObject(body.getOrDefault("postData","{}"))); return response(Response.Status.OK,"application/json","{\"ok\":true}");
                }
                return response(Response.Status.NOT_FOUND,"text/plain","Not found");
            }catch(Exception ex){return response(Response.Status.INTERNAL_ERROR,"text/plain","Request failed");}
        }
    }
}
