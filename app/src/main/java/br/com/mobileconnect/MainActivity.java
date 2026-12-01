package br.com.mobileconnect;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.PersistableBundle;
import android.os.SystemClock;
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
    private Button toggle, copyButton, shareButton;
    private String pairingUrl;
    private volatile boolean visible;
    private long pauseDeadline;
    private static final long PAUSE_LIMIT = 90000L;
    private Bridge server;
    private final Runnable expirePause = () -> { if (!visible && server != null) stopBridge(); };
    private volatile String currentUrl = "https://example.com";
    private volatile boolean active = false;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private final java.util.concurrent.atomic.AtomicBoolean capturing = new java.util.concurrent.atomic.AtomicBoolean();
    private static final int PORT = 8765;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12,12,12,0);
        status = new TextView(this); status.setText("Conexão desligada. Use apenas rede própria e autorizada.");
        status.setTextIsSelectable(true); root.addView(status);
        toggle = new Button(this); toggle.setText("Iniciar conexão local"); root.addView(toggle);
        toggle.setOnClickListener(v -> { if(server != null) stopBridge(); else chooseNetwork(); });
        LinearLayout actions = new LinearLayout(this);
        copyButton = new Button(this); copyButton.setText("Copiar endereço");
        shareButton = new Button(this); shareButton.setText("Compartilhar");
        actions.addView(copyButton,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        actions.addView(shareButton,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        root.addView(actions); copyButton.setEnabled(false); shareButton.setEnabled(false);
        copyButton.setOnClickListener(v -> copyAddress());
        shareButton.setOnClickListener(v -> shareAddress());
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
