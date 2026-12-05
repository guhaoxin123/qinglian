package io.ghx.vpn;

import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import android.net.http.SslError;
import io.ghx.vpn.net.SpeedWebPolicy;
import io.ghx.vpn.ui.*;
import java.io.ByteArrayInputStream;

/** A third-party webpage, not a native/node benchmark. No VPN/core operations or JS bridges. */
public final class SpeedWebActivity extends BaseActivity {
 private LinearLayout container;private TextView status,open,stop;private volatile WebView web;
 private boolean first,failed;private volatile boolean foreground;
 private String t(String zh,String en){return L10n.t(this,zh,en);}
 @Override protected void onCreate(Bundle state){super.onCreate(state);first=state==null;
  LinearLayout body=Ui.column(this);body.setBackgroundColor(Ui.BG);int p=Ui.dp(this,12);body.setPadding(p,p,p,p);
  TextView back=button(t("‹ 返回","‹ Back"));back.setOnClickListener(v->finish());body.addView(back);
  body.addView(Ui.text(this,t("Cloudflare 测速","Cloudflare Speed Test"),20f,Ui.TEXT));
  body.addView(Ui.text(this,t("speed.cloudflare.com · 本应用网络，非节点测速。Cloudflare 会接收 IP/测量数据，测试可能消耗大量流量。","speed.cloudflare.com · This app’s network, not the selected node. Cloudflare receives IP/measurement data; testing can use substantial data."),12f,Ui.TEXT_DIM));
  LinearLayout actions=Ui.row(this);open=button(t("重新打开","Open again"));open.setOnClickListener(v->confirmOpen());actions.addView(open);stop=button(t("停止网页","Stop page"));stop.setOnClickListener(v->{closeWeb();status.setText(t("已停止，点击重新打开会重新加载网页。","Stopped. Open again to reload the page."));});actions.addView(stop);body.addView(actions);
  status=Ui.text(this,t("尚未加载；点击重新打开。","Not loaded; tap Open again."),12f,Ui.TEXT_DIM);body.addView(status);
  container=Ui.column(this);body.addView(container,new LinearLayout.LayoutParams(-1,0,1));setContentView(body);stop.setEnabled(false);
 }
 private TextView button(String text){TextView b=Ui.text(this,text,14f,Ui.ACCENT_TEXT);b.setPadding(Ui.dp(this,6),Ui.dp(this,10),Ui.dp(this,18),Ui.dp(this,10));return b;}
 private void confirmOpen(){android.app.AlertDialog d=new android.app.AlertDialog.Builder(this).setTitle(t("重新打开测速网页？","Reopen the speed page?"))
  .setMessage(t("重新加载可能立即开始测速并消耗流量；Cloudflare 会接收连接 IP 与测量信息。使用本应用网络，非节点速度。","Reloading may immediately start tests and use data. Cloudflare receives the connection IP and measurements. Uses this app’s network, not the selected node."))
  .setNegativeButton(t("取消","Cancel"),null).setPositiveButton(t("打开","Open"),(a,b)->openWeb()).show();Ui.tintDialog(d);}
 private void openWeb(){if(!foreground||isFinishing()||isDestroyed())return;closeWeb();failed=false;
  try{final WebView w=new WebView(this);web=w;WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);s.setGeolocationEnabled(false);s.setMediaPlaybackRequiresUserGesture(true);s.setCacheMode(WebSettings.LOAD_NO_CACHE);s.setSaveFormData(false);if(Build.VERSION.SDK_INT>=26)s.setSafeBrowsingEnabled(true);CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
   ServiceWorkerController worker=ServiceWorkerController.getInstance();ServiceWorkerWebSettings ws=worker.getServiceWorkerWebSettings();ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setCacheMode(WebSettings.LOAD_NO_CACHE);ws.setBlockNetworkLoads(false);worker.setServiceWorkerClient(new ServiceWorkerClient(){@Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request){return web==w&&foreground&&SpeedWebPolicy.resource(request.getUrl().toString())?null:blocked();}});
   w.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}@Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}@Override public boolean onShowFileChooser(WebView view,android.webkit.ValueCallback<android.net.Uri[]> callback,FileChooserParams params){callback.onReceiveValue(null);return true;}});
   w.setDownloadListener((url,ua,disposition,mime,length)->{if(web==w)status.setText(t("网页文件下载已禁用。","Web file downloads are disabled."));});
   w.setWebViewClient(new WebViewClient(){
    private boolean block(String url){if(SpeedWebPolicy.navigation(url))return false;if(web==w)status.setText(t("仅允许在此打开 Cloudflare 测速站点，不跳转外部链接或应用。","Only the Cloudflare speed site opens here; external links/apps are blocked."));return true;}
    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){return request.isForMainFrame()?block(request.getUrl().toString()):!SpeedWebPolicy.resource(request.getUrl().toString());}
    @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return block(url);}
    @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request){if(web==w&&foreground&&SpeedWebPolicy.resource(request.getUrl().toString()))return null;return blocked();}
    @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,SslError error){handler.cancel();fail(w,t("HTTPS 证书验证失败，已停止；不会跳过校验。","HTTPS certificate verification failed; stopped without bypassing verification."));}
    @Override public void onReceivedHttpAuthRequest(WebView v,HttpAuthHandler handler,String host,String realm){handler.cancel();}
    @Override public void onReceivedClientCertRequest(WebView v,ClientCertRequest request){request.cancel();}
    @Override public void onReceivedError(WebView v,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame())fail(w,t("网页加载失败，请检查网络或更新 Android System WebView 后重试。","Page failed to load. Check the network or update Android System WebView, then retry."));}
    @Override public void onReceivedHttpError(WebView v,WebResourceRequest request,WebResourceResponse response){if(request.isForMainFrame()&&response.getStatusCode()>=400)fail(w,t("测速站点暂不可用；请稍后重试。","The speed site is unavailable; try again later."));}
    @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){if(web==w&&!SpeedWebPolicy.navigation(url))fail(w,t("已阻止离开测速站点。","Navigation away from the speed site was blocked."));}
    @Override public void onPageFinished(WebView v,String url){if(web==w&&!failed&&SpeedWebPolicy.navigation(url))status.setText(t("请使用网页内 Start/开始；结果和流量由官网控制。离开本页即关闭。","Use Start on the page. The site controls results and traffic. Leaving closes it."));}
    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){if(web==w){closeWeb();status.setText(t("WebView 已退出，请手动重新打开。","WebView exited. Reopen manually."));}return true;}
   });container.addView(w,new LinearLayout.LayoutParams(-1,-1));stop.setEnabled(true);status.setText(t("正在加载 Cloudflare 测速网页…","Loading Cloudflare Speed Test…"));w.loadUrl(SpeedWebPolicy.HOME);
  }catch(RuntimeException|LinkageError e){closeWeb();status.setText(t("无法启动 WebView，请启用或更新系统 WebView。","Could not start WebView. Enable or update the system WebView."));}
 }
 private void fail(WebView w,String message){if(web!=w)return;failed=true;closeWeb();status.setText(message);}
 private static WebResourceResponse blocked(){return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
 private void closeWeb(){WebView w=web;web=null;if(stop!=null)stop.setEnabled(false);if(w==null)return;
  try{ServiceWorkerController worker=ServiceWorkerController.getInstance();worker.getServiceWorkerWebSettings().setBlockNetworkLoads(true);worker.setServiceWorkerClient(null);}catch(RuntimeException|LinkageError ignored){}
  container.removeView(w);
  try{w.getSettings().setBlockNetworkLoads(true);w.stopLoading();w.onPause();w.setWebChromeClient(null);w.setWebViewClient(new WebViewClient());w.removeAllViews();}catch(RuntimeException ignored){}
  finally{try{w.destroy();}catch(RuntimeException ignored){}}
 }
 @Override protected void onResume(){super.onResume();if(isAppearanceRecreating())return;foreground=true;if(first){first=false;openWeb();}}
 @Override protected void onPause(){foreground=false;first=false;boolean running=web!=null;closeWeb();if(running)status.setText(t("离开页面，网页已关闭；不会自动恢复测速。","Page closed on leaving; testing will not resume automatically."));super.onPause();}
 @Override protected void onDestroy(){closeWeb();super.onDestroy();}
}
