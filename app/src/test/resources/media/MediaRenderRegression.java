package dev.miyonlama.agentwidget.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;

/** Device regressions without a test-library dependency; built by run-render-regressions.ps1. */
public final class MediaRenderRegression extends Instrumentation {
    private Bundle arguments;
    @Override public void onCreate(Bundle args) { arguments = args; start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            switch (arguments.getString("mode", "html")) {
                case "snapshot": snapshotRead(); break;
                case "transition": staticTransition(); break;
                case "recovery": recoveryFixture(); break;
                default: fullHtml();
            }
            result.putString("stream", "MEDIA_REGRESSION_PASS " + arguments.getString("mode", "html"));
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", "MEDIA_REGRESSION_FAIL " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
    private void require(boolean value, String message) { if (!value) throw new AssertionError(message); }

    private void recoveryFixture() throws Exception {
        int id = Integer.parseInt(arguments.getString("widgetId", "0"));
        require(id > 0 && id != 46 && id != 47 && id != 48 && id != 49,
            "Recovery injection requires a disposable widget");
        Context target = getTargetContext();
        int[] installed = AppWidgetManager.getInstance(target).getAppWidgetIds(
            new ComponentName(target, "dev.miyonlama.agentwidget.AgentWidgetProvider"));
        require(java.util.Arrays.stream(installed).anyMatch(value -> value == id), "Fixture widget is not installed");
        File root = new File(target.getExternalFilesDir(null), "widgets/" + id);
        require(new File(root, "layout/widget.html").isFile(), "Fixture workspace is missing");
        Files.writeString(new File(root, "layout/widget.html").toPath(),
            "<html><body style='margin:0;background:#000'></body></html>");
        Files.writeString(new File(root.getParentFile(), ".agent-" + id + "-recovery").toPath(), "publication required");
    }

    private void snapshotRead() throws Exception {
        int widgetId = Integer.parseInt(arguments.getString("widgetId", "49"));
        File data = new File(getTargetContext().getExternalFilesDir(null), "widgets/" + widgetId + "/layout/data.json");
        require("true".equals(new JSONObject(Files.readString(data.toPath())).opt("agent.media.enabled")),
            "Snapshot regression needs an installed live instance");
        Class<?> type = Class.forName("dev.miyonlama.agentwidget.MediaRuntime");
        Object runtime = type.getField("INSTANCE").get(null);
        Field ids = type.getDeclaredField("liveIds"); ids.setAccessible(true);
        Field context = type.getDeclaredField("appContext"); context.setAccessible(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try {
                Object previousIds = ids.get(runtime), previousContext = context.get(runtime);
                try {
                    // Reproduce an uninitialized publication registry without altering installed widgets.
                    ids.set(runtime, Collections.emptySet()); context.set(runtime, null);
                    type.getMethod("current", Context.class).invoke(runtime, getTargetContext());
                    require(((Set<?>) ids.get(runtime)).isEmpty(), "Snapshot read enrolled home consumers and queued publications");
                    require(context.get(runtime) == null, "Snapshot read initialized publication context");
                } finally { ids.set(runtime, previousIds); context.set(runtime, previousContext); }
            } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private void fullHtml() throws Exception {
        Context target = getTargetContext();
        String title = "<!--<script>";
        String data = new JSONObject().put("agent.media.enabled", "true")
            .put("media.status", "paused").put("media.title", title)
            .put("media.artist", "</script><script>window.untrusted=true</script>")
            .put("media.app", "Regression player").put("media.canPlay", "true")
            .put("media.canNext", "true").toString();
        String html;
        try (java.io.InputStream input = target.getAssets().open("templates/media/widget.html")) {
            html = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        Class<?> rendererType = Class.forName("dev.miyonlama.agentwidget.WidgetRenderer");
        Object renderer = rendererType.getConstructor(Context.class, File.class, File.class)
            .newInstance(target, target.getCacheDir(), null);
        java.lang.reflect.Method inject = rendererType.getDeclaredMethod("withData", String.class, String.class);
        inject.setAccessible(true);
        String document = (String) inject.invoke(renderer, html, data);
        CountDownLatch loaded = new CountDownLatch(1);
        AtomicReference<String> observed = new AtomicReference<>();
        AtomicReference<WebView> view = new AtomicReference<>();
        runOnMainSync(() -> {
            WebView web = new WebView(target); view.set(web);
            web.getSettings().setJavaScriptEnabled(true);
            web.layout(0, 0, 688, 356);
            web.setWebViewClient(new WebViewClient() {
                @Override public void onPageFinished(WebView web, String url) {
                    web.evaluateJavascript("JSON.stringify({title:document.querySelector('.title')?.textContent,"
                        + "play:document.querySelector('[data-agent-action=\"media.play\"]')?.disabled===false,"
                        + "injected:window.untrusted===true})", value -> { observed.set(value); loaded.countDown(); });
                }
            });
            web.loadDataWithBaseURL("https://agentwidget.local/", document, "text/html", "UTF-8", null);
        });
        try {
            require(loaded.await(8, TimeUnit.SECONDS), "Full HTML did not finish loading");
            Object decoded = new org.json.JSONTokener(observed.get()).nextValue();
            JSONObject dom = new JSONObject((String) decoded);
            require(title.equals(dom.optString("title")), "Metadata consumed widget markup: " + dom);
            require(dom.optBoolean("play"), "Transport markup or script was lost: " + dom);
            require(!dom.optBoolean("injected"), "Metadata executed as script");
        } finally { runOnMainSync(() -> view.get().destroy()); }
    }

    private AccessibilityNodeInfo node(String label) {
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        return find(root, label);
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo item, String label) {
        if (item == null) return null;
        if (label.contentEquals(item.getText() == null ? "" : item.getText())
            || label.contentEquals(item.getContentDescription() == null ? "" : item.getContentDescription())) return item;
        for (int i = 0; i < item.getChildCount(); i++) {
            AccessibilityNodeInfo hit = find(item.getChild(i), label);
            if (hit != null) return hit;
        }
        return null;
    }
    private AccessibilityNodeInfo awaitNode(String label) {
        long end = SystemClock.elapsedRealtime() + 8000;
        do {
            AccessibilityNodeInfo hit = node(label);
            if (hit != null) return hit;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < end);
        throw new AssertionError("Missing UI: " + label);
    }
    private void click(String label) {
        AccessibilityNodeInfo item = awaitNode(label);
        item.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());
        SystemClock.sleep(150);
        item = awaitNode(label);
        Rect bounds = new Rect(); item.getBoundsInScreen(bounds);
        require(item.isVisibleToUser() && !bounds.isEmpty(), "UI is offscreen: " + label + " " + bounds);
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, bounds.centerX(), bounds.centerY(), 0);
        MotionEvent up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, bounds.centerX(), bounds.centerY(), 0);
        sendPointerSync(down); sendPointerSync(up); down.recycle(); up.recycle();
    }
    private int previewHash() {
        Rect bounds = new Rect(); awaitNode("Widget preview").getBoundsInScreen(bounds);
        Bitmap screen = getUiAutomation().takeScreenshot();
        require(screen != null && !bounds.isEmpty(), "Preview is not visible");
        Bitmap crop = Bitmap.createBitmap(screen, bounds.left, bounds.top, bounds.width(), bounds.height());
        int[] pixels = new int[crop.getWidth() * crop.getHeight()];
        crop.getPixels(pixels, 0, crop.getWidth(), 0, 0, crop.getWidth(), crop.getHeight());
        int hash = java.util.Arrays.hashCode(pixels); crop.recycle(); screen.recycle(); return hash;
    }
    private void staticTransition() throws Exception {
        int id = Integer.parseInt(arguments.getString("widgetId", "49"));
        Context target = getTargetContext();
        File layout = new File(target.getExternalFilesDir(null), "widgets/" + id + "/layout");
        byte[] html = Files.readAllBytes(new File(layout, "widget.html").toPath());
        byte[] data = Files.readAllBytes(new File(layout, "data.json").toPath());
        Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setComponent(new ComponentName(target, "dev.miyonlama.agentwidget.GuiActivity"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity = startActivitySync(intent);
        try {
            awaitNode("Media access and recovery");
            int before = previewHash();
            click("Templates"); click("Clock"); click("Load");
            long end = SystemClock.elapsedRealtime() + 8000;
            boolean changed = false;
            do {
                if (node("Widget preview") != null && node("Load") == null && previewHash() != before) { changed = true; break; }
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < end);
            require(changed, "Static preset retained the live preview or canceled the new render");
            require(java.util.Arrays.equals(html, Files.readAllBytes(new File(layout, "widget.html").toPath())), "Unsaved template changed installed HTML");
            require(java.util.Arrays.equals(data, Files.readAllBytes(new File(layout, "data.json").toPath())), "Unsaved template changed installed data");
        } finally { runOnMainSync(activity::finish); }
    }
}
