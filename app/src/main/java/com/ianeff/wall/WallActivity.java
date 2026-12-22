package com.ianeff.wall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebRequestError;

/**
 * Shows one web page full screen, in Firefox's engine, as the frame's Home app.
 *
 * <p>Change the page: adb shell "am start -n com.ianeff.wall/.WallActivity --es url 'https://...'"
 *
 * <p>Save the Grafana login it signs in with (assets/login) by adding --es user and --es password.
 *
 * <p>Hold two fingers still for 1.5 s for the menu (reload, Android Settings, Frameo).
 */
public class WallActivity extends Activity {
  private static final String TAG = "HeapWall";
  private static final String DEFAULT_URL =
      "https://grafana.k8s.cluster.recurse.com/d/rc-readout?kiosk";
  private static final String FRAMEO = "net.frameo.frame";
  // At boot the first loads fail until Wi-Fi is up and NTP has set the clock (about 50 s).
  private static final long RETRY_MS = 5_000;
  // An error page served by the gateway counts as a load, so only a reload clears it.
  private static final long RELOAD_MS = 60 * 60 * 1000;
  // The frame has no navigation bar, so come back from Settings without one.
  private static final long RETURN_MS = 5 * 60 * 1000;
  private static final long CLOCK_SLOP_MS = 60 * 1000;
  private static final long HOLD_MS = 1_500;
  private static final float HOLD_SLOP_PX = 60;

  private static GeckoRuntime runtime; // one per process

  private final Handler handler = new Handler(Looper.getMainLooper());
  private final float[] holdX = new float[2];
  private final float[] holdY = new float[2];
  private GeckoSession session;

  /** Gives login.js the saved login, and logs how it went. */
  private final WebExtension.MessageDelegate login = new WebExtension.MessageDelegate() {
    @Override
    public GeckoResult<Object> onMessage(String app, Object message, WebExtension.MessageSender from) {
      int status = message instanceof JSONObject ? ((JSONObject) message).optInt("status") : 0;
      if (status != 0) {
        Log.i(TAG, "Grafana login answered " + status);
        return null;
      }
      SharedPreferences saved = getPreferences(MODE_PRIVATE);
      Map<String, String> reply = new HashMap<>();
      reply.put("url", url());
      reply.put("user", saved.getString("user", ""));
      reply.put("password", saved.getString("password", ""));
      return GeckoResult.fromValue(new JSONObject(reply).toString()); // Gecko refuses a JSONObject
    }
  };

  private final Runnable load = this::load;
  private final Runnable menu = this::showMenu;
  private final Runnable comeBack =
      () -> startActivity(new Intent(this, WallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (runtime == null) {
      runtime = GeckoRuntime.create(getApplicationContext(),
          new GeckoRuntimeSettings.Builder().consoleOutput(true).build());
    }
    saveLogin(getIntent());
    saveUrl(getIntent());

    session = new GeckoSession();
    session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
      @Override
      public GeckoResult<String> onLoadError(GeckoSession s, String uri, WebRequestError error) {
        Log.w(TAG, "Load failed, category " + error.category + " code " + error.code + "; retrying");
        if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) setClock();
        loadIn(RETRY_MS);
        return GeckoResult.fromValue("data:text/html;charset=utf-8,"
            + Uri.encode("<body style='background:#111217;color:#ccccdc;font:28px sans-serif;"
                + "display:flex;height:95vh;align-items:center;justify-content:center'>"
                + "Waiting for the dashboard\u2026"));
      }
    });
    session.setContentDelegate(new GeckoSession.ContentDelegate() {
      @Override
      public void onCrash(GeckoSession s) {
        Log.w(TAG, "Page process crashed; reopening");
        loadIn(RETRY_MS);
      }

      @Override
      public void onKill(GeckoSession s) {
        Log.w(TAG, "Page process killed; reopening");
        loadIn(RETRY_MS);
      }

      @Override
      public void onFirstContentfulPaint(GeckoSession s) {
        Log.i(TAG, "First paint");
      }
    });
    session.open(runtime);
    GeckoView view = new GeckoView(this);
    view.setSession(session);
    setContentView(view);
    runtime.getWebExtensionController()
        .ensureBuiltIn("resource://android/assets/login/", "login@wall.ianeff.com")
        .accept(extension -> {
          session.getWebExtensionController().setMessageDelegate(extension, login, "wall");
          load();
        }, e -> {
          Log.w(TAG, "No automatic login: " + e);
          load();
        });
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    if (saveLogin(intent) | saveUrl(intent)) load(); // the Home key also lands here, with nothing to change
  }

  @Override
  protected void onResume() {
    super.onResume();
    handler.removeCallbacks(comeBack);
  }

  @Override
  protected void onStop() {
    super.onStop();
    handler.postDelayed(comeBack, RETURN_MS);
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    session.close();
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {} // nothing is behind the wall

  @Override
  public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (focused) {
      getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
          | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent e) {
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
      for (int i = 0; i < 2; i++) {
        holdX[i] = e.getX(i);
        holdY[i] = e.getY(i);
      }
      handler.postDelayed(menu, HOLD_MS);
    } else if (action != MotionEvent.ACTION_MOVE || moved(e)) {
      handler.removeCallbacks(menu);
    }
    return super.dispatchTouchEvent(e);
  }

  private boolean moved(MotionEvent e) {
    if (e.getPointerCount() != 2) return true;
    for (int i = 0; i < 2; i++) {
      if (Math.hypot(e.getX(i) - holdX[i], e.getY(i) - holdY[i]) > HOLD_SLOP_PX) return true;
    }
    return false;
  }

  private void load() {
    if (!session.isOpen()) session.open(runtime); // closed by a crash or a kill
    session.loadUri(url());
    loadIn(RELOAD_MS);
  }

  /**
   * Sets the clock from the dashboard server's Date header, over plain HTTP. A power cut resets the
   * clock to 2025, every certificate then looks not yet valid, and Android's own NTP sync doesn't
   * always run on this frame. The shell command is AlarmManager.setTime, which needs root.
   */
  private void setClock() {
    String host = Uri.parse(url()).getHost();
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL("http://" + host + "/").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(4_000);
        c.setReadTimeout(4_000);
        long date = c.getDate(); // 0 if there is none
        c.disconnect();
        if (date == 0 || Math.abs(date - System.currentTimeMillis()) < CLOCK_SLOP_MS) return;
        Process p = new ProcessBuilder("su", "0", "service", "call", "alarm", "2", "i64", "" + date)
            .redirectErrorStream(true).start();
        String out = new BufferedReader(new InputStreamReader(p.getInputStream())).readLine();
        Log.i(TAG, "Clock was wrong; set from " + host + ", exit " + p.waitFor() + ": " + out);
      } catch (IOException | InterruptedException e) {
        Log.w(TAG, "Could not set the clock: " + e);
      }
    }).start();
  }

  private void loadIn(long ms) {
    handler.removeCallbacks(load);
    handler.postDelayed(load, ms);
  }

  private String url() {
    return getPreferences(MODE_PRIVATE).getString("url", DEFAULT_URL);
  }

  /** Saves the intent's "url" extra for this and later starts. Only http and https are accepted. */
  private boolean saveUrl(Intent intent) {
    String url = intent.getStringExtra("url");
    if (url == null || !url.matches("(?i)https?://.+")) return false;
    getPreferences(MODE_PRIVATE).edit().putString("url", url).apply();
    return true;
  }

  private boolean saveLogin(Intent intent) {
    String user = intent.getStringExtra("user");
    String password = intent.getStringExtra("password");
    if (user == null || password == null) return false;
    getPreferences(MODE_PRIVATE).edit().putString("user", user).putString("password", password).apply();
    return true;
  }

  private void showMenu() {
    new AlertDialog.Builder(this)
        .setTitle("Heap Wall")
        .setItems(new String[] {"Reload", "Android Settings", "Frameo app info"}, (d, which) -> {
          if (which == 0) load();
          else if (which == 1) startActivity(new Intent(Settings.ACTION_SETTINGS));
          else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
              Uri.parse("package:" + FRAMEO)));
        })
        .setNegativeButton("Back to the wall", null)
        .show();
  }
}
