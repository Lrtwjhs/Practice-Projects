/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.ui.HourlyChartView;
import com.lumina.weather.ui.SkyView;
import com.lumina.weather.ui.SunPathView;
import com.lumina.weather.ui.SwipeFrameLayout;
import com.lumina.weather.ui.TempBarView;
import com.lumina.weather.ui.WeatherIconView;
import com.lumina.weather.util.Locator;
import com.lumina.weather.util.Lunar;
import com.lumina.weather.util.Tips;
import com.lumina.weather.util.Units;
import com.lumina.weather.util.WCode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class MainActivity extends Activity {
    private static final long FULL_MS = 1800000;
    private static final int REQ_CITY = 1001;
    private static final long TICK_MS = 21000;
    /* 顶栏横幅的兜底色（夜间深蓝），收到天气后按天空顶部色渐变过去 */
    private static final int HEADER_TINT_DEFAULT = Color.rgb(15, 26, 46);
    private static final String[] WEEK_NAMES = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
    private ImageView btnRefresh;
    private ArrayList<Models.City> cities;
    private View content;
    private LinearLayout dailyList;
    private GridLayout detailGrid;
    private HourlyChartView hourlyChart;
    private WeatherIconView ivBigIcon;
    private ImageView ivLocated;
    private Models.Bundle lastBundle;
    private GridLayout lifeGrid;
    private SwipeFrameLayout root;
    private SkyView sky;
    private SunPathView sunPath;
    private Locator locator;
    private View headerBar;
    /*
     * 顶栏横幅底色：由当前天气的天空顶部色竖向渐隐到底，滚动时才显形。
     * 原先用 ColorDrawable 单色，每次 setColor 会把透明度重置成 255——首屏一渲染天气
     * 就压出一条不透明色带，把整屏天空割开。改成渐变后即使显形也是从天空中"长出来"的过渡。
     */
    private final GradientDrawable headerBg = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{HEADER_TINT_DEFAULT, HEADER_TINT_DEFAULT, Color.TRANSPARENT});
    /* 顶栏横幅当前的天气色：换天气时按 600ms 渐变过去，与 SkyView 的换色同节奏 */
    private int headerTint = HEADER_TINT_DEFAULT;
    /* 滚动决定的显形程度（0~255）。setColors 会重置透明度，每次刷色后要按它重放 */
    private int headerAlpha = 0;
    private ValueAnimator headerTintAnim;
    private TextView tvAqi;
    private TextView tvCity;
    private TextView tvCond;
    private TextView tvDate;
    private TextView tvFeels;
    private TextView tvFooter;
    private TextView tvTemp;
    private TextView tvVersion;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int index = 0;
    private boolean loading = false;
    private boolean softLoading = false;
    private boolean switching = false;
    /* 当前显示的是"正在获取天气…"占位，数据回来时要淡入 */
    private boolean placeholder = false;
    /* 首屏停在"定位中"的空态：定位失败要提示，渲染出真实数据即退出 */
    private boolean emptyMode = false;
    /* 定位流程进行中（含权限弹窗挂着）：重复触发直接忽略，保证转圈计数配对 */
    private boolean locateBusy = false;
    /**
     * 本次定位是否已经把「定位中…」写到顶栏。
     * 缓存命中时定位几十毫秒就结束，这时写上去只会闪一下——先压着，秒回就干脆不写。
     */
    private boolean locateTextShown = false;
    /** 压住「定位中…」的延时任务；定位提前结束要撤掉，否则会盖掉真实城名 */
    private Runnable locateTextDelay;
    /** 顶栏「定位中…」的最小驻留门槛：短于此不显示，长于此才值得让用户看见 */
    private static final long LOCATE_TEXT_DELAY_MS = 120L;
    /** 上一条提示条与它的性质：只有「过程性」提示允许被下一条顶掉 */
    private Toast lastToast;
    /** true 表示上一条弹的是过程性提示（定位中…），可随时被顶掉；错误与结果提示为 false，宁可排队也不丢 */
    private boolean lastToastIsProcess = false;
    /** 压住「已定位到 XX」的一拍：等城名轻点放大收完再说话，三个变化不在同一帧挤成一团 */
    private Runnable locateBeat;
    /** 与 pulseCityName 的 120ms 放大 + 180ms 回弹对齐，改一处必须改另一处，Unit400 有断言盯着 */
    private static final long LOCATE_BEAT_MS = 300L;
    /* 用户在本会话内手动切过/选过/添加过城市：定位结果不再抢走当前页 */
    private boolean userNavigated = false;
    /* 主页滚动容器。每次回到可见都拉回顶部，上次停留的滚动位置不该带进下一次 */
    private ScrollView scroller;
    /* 定位成功自带一次闪动，这一次不再叠加淡入 */
    private boolean suppressFadeIn = false;
    private ObjectAnimator spinAnim;
    private ObjectAnimator breatheAnim;
    private long lastFull = 0;
    private long tickPauseUntil = 0;
    private String lastDateLine = "";
    /* 详情、生活指数两排格子复用同一批视图，之后只更新数值 */
    private final ArrayList<LinearLayout> detailCells = new ArrayList<>();
    private final ArrayList<LinearLayout> lifeCells = new ArrayList<>();
    /* 15 天预报的行复用，行数固定，建满一次后不再 inflate */
    private final ArrayList<DailyRow> dailyRows = new ArrayList<>();

    /** 一行 15 天预报的子视图引用，避免复用后每次 findViewById 走一遍树 */
    private static final class DailyRow {
        View root;
        TextView date;
        TextView cond;
        TextView tMin;
        TextView tMax;
        WeatherIconView icon;
        TempBarView bar;
    }
    private final Runnable ticker = new Runnable() { // from class: com.lumina.weather.MainActivity.1
        @Override // java.lang.Runnable
        public void run() {
            MainActivity.this.tick();
            MainActivity.this.ui.postDelayed(this, MainActivity.TICK_MS);
        }
    };

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        CrashGuard.install(this);
        getWindow().getDecorView().setSystemUiVisibility(1280);
        this.root = (SwipeFrameLayout) getLayoutInflater().inflate(R.layout.activity_main, (ViewGroup) null);
        if (this.root != null) {
            setContentView(this.root);
            this.sky = (SkyView) findByType(this.root, SkyView.class);
            this.hourlyChart = (HourlyChartView) findByType(this.root, HourlyChartView.class);
            this.sunPath = (SunPathView) findByType(this.root, SunPathView.class);
            this.ivBigIcon = (WeatherIconView) findByType(this.root, WeatherIconView.class);
            this.content = findViewById(R.id.content);
            this.tvCity = (TextView) findViewById(R.id.tvCity);
            this.tvTemp = (TextView) findViewById(R.id.tvTemp);
            this.tvCond = (TextView) findViewById(R.id.tvCond);
            this.tvFeels = (TextView) findViewById(R.id.tvFeels);
            this.tvAqi = (TextView) findViewById(R.id.tvAqi);
            this.tvFooter = (TextView) findViewById(R.id.tvFooter);
            this.tvVersion = (TextView) findViewById(R.id.tvVersion);
            if (this.tvVersion != null) {
                // 落款年份取设备当前年份：跨年后不必重新打包，版权年份也不会停在打包那年
                this.tvVersion.setText(this.tvVersion.getText().toString().replaceFirst("©\\d{4}", "©" + Calendar.getInstance().get(Calendar.YEAR)));
            }
            this.tvDate = (TextView) findViewById(R.id.tvDate);
            this.ivLocated = (ImageView) findViewById(R.id.ivLocated);
            this.dailyList = (LinearLayout) findViewById(R.id.dailyList);
            this.detailGrid = (GridLayout) findViewById(R.id.detailGrid);
            this.lifeGrid = (GridLayout) findViewById(R.id.lifeGrid);
            this.btnRefresh = (ImageView) findViewById(R.id.btnRefresh);
            this.headerBar = this.root.findViewWithTag("headerBar");
            if (this.headerBar != null) {
                this.headerBar.setBackground(this.headerBg);
                // 首屏必须完全透明：横幅只在往下滚动后才渐显，一起手就压一条色带会把天空割开
                this.headerBg.setAlpha(0);
            }
            this.scroller = (ScrollView) findViewById(R.id.scroller);
            this.scroller.setOnScrollChangeListener(new View.OnScrollChangeListener() { // from class: com.lumina.weather.MainActivity.11
                @Override // android.view.View.OnScrollChangeListener
                public void onScrollChange(View view, int i, int i2, int i3, int i4) {
                    // 显形程度只由滚动量决定（约滚 85px 到全实），与天气换色互不干扰
                    MainActivity.this.headerAlpha = Math.min(255, i2 * 3);
                    MainActivity.this.headerBg.setAlpha(MainActivity.this.headerAlpha);
                }
            });
            this.cities = Prefs.get(this).getCities();
            this.index = Prefs.get(this).resolveIndex(this.cities);
            // 进 App 就落在定位城：定位城固定首位，只要它在就直接显示，不等定位回来
            boolean hasLocated = false;
            for (int i3 = 0; i3 < this.cities.size(); i3++) {
                if (this.cities.get(i3).located) {
                    this.index = i3;
                    hasLocated = true;
                    break;
                }
            }
            updateDateLine();
            findViewById(R.id.btnCity).setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.MainActivity.2
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.startActivityForResult(new Intent(MainActivity.this, (Class<?>) CityActivity.class), MainActivity.REQ_CITY);
                }
            });
            this.btnRefresh.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.MainActivity.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.refresh(true);
                }
            });
            this.ivLocated.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.MainActivity.8
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.locateHere(true);
                }
            });
            // 图标本体只有 18dp，指尖很难踩准；热区扩到 44dp（Material 最小触控尺寸）。
            // 这块区域除了定位没有别的操作，放大了不会误触旁边的城市名
            expandLocateHitArea();
            if (this.root != null) {
                this.root.setOnSwipeListener(new SwipeFrameLayout.OnSwipeListener() { // from class: com.lumina.weather.MainActivity.4
                    @Override // com.lumina.weather.ui.SwipeFrameLayout.OnSwipeListener
                    public void onSwipeLeft() {
                        MainActivity.this.switchCity(1);
                    }

                    @Override // com.lumina.weather.ui.SwipeFrameLayout.OnSwipeListener
                    public void onSwipeRight() {
                        MainActivity.this.switchCity(-1);
                    }
                });
            }
            if (hasLocated) {
                showCity();
            } else {
                // 首装或定位城被删：首屏先定位，不落在保底的北京上。
                // 北京垫在列表里，左右滑动或去城市页仍能看到
                showEmptyState();
            }
            // 进 App 自动定位一次：定位城已在就静默更新数据，不在（首装/被删）才置顶切入；
            // 未授权时走系统权限弹窗，拒绝则停留当前城市
            locateHere(false);
            return;
        }
        finish();
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        if (i != REQ_CITY) {
            return;
        }
        int i3 = this.index;
        String strOldKey = (i3 >= 0 && i3 < this.cities.size()) ? this.cities.get(i3).key() : null;
        this.cities = Prefs.get(this).getCities();
        if (this.cities.isEmpty()) {
            // 删光全部城市返回：先落空态引导，再自动触发一次定位兜底（与首装一致）。
            // 进 App 时创建的那一轮定位可能还没结束：权限弹窗挂着、3 秒收敛未到、或逆地理
            // 网络请求仍在进行。此时 locateBusy 仍为 true，直接调 locateHere 会被重入守卫
            // 吞掉，定位永不重启，主页永久停在「正在定位你的城市…」卡死。先复位上一轮
            // 定位状态、停掉旧 Locator，再重新发起一次。
            this.index = 0;
            showCity();
            // 回到空态即视为「未主动切城」：否则上一轮 userNavigated 还停在 true，
            // 重新定位成功后 applyLocated 会走「静默保位」分支只改城名不调 showCity，
            // 天气数据永远不渲染（要手动滑/刷新才出）
            this.userNavigated = false;
            if (this.locateBusy) {
                endLocateUi();
            }
            if (this.locator != null) {
                this.locator.stop();
            }
            locateHere(false);
            return;
        }
        int iResolveIndex = Prefs.get(this).resolveIndex(this.cities);
        // 判据用城市本身而不是索引：删掉当前城市后 currentIndex 会落到同一索引上的另一个城市，
        // 索引没变但城市换了，原先这种情况会退回整屏硬切
        if (strOldKey != null && !strOldKey.equals(this.cities.get(iResolveIndex).key())) {
            // 从城市页选完返回也走双页平移，原先是整屏瞬间替换
            transitionTo(iResolveIndex, iResolveIndex >= i3 ? 1 : -1);
            return;
        }
        this.index = iResolveIndex;
        this.userNavigated = true;
        // 添加页现在留在原页、不再切城，返回时 currentKey 可能还空着，
        // 与本次实际显示的城对齐，别让指针悬空。
        // 索引与键必须一起写：只写键的话，等这个城日后被删掉，
        // resolveIndex 回落到的 currentIndex 还是上一次的旧值，会落到别的城市上
        Prefs prefs = Prefs.get(this);
        prefs.setCurrentIndex(iResolveIndex);
        prefs.setCurrentKey(this.cities.get(iResolveIndex).key());
        showCity();
    }

    @Override // android.app.Activity
    protected void onStart() {
        super.onStart();
        // 点图标进来、从城市页返回，主页一律从顶部开始：
        // 上次停留的滚动位置会让首屏内容被顶出去一截，顶部横幅提前露出来
        if (this.scroller != null) {
            this.scroller.scrollTo(0, 0);
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.ui.removeCallbacks(this.ticker);
        this.ui.postDelayed(this.ticker, TICK_MS);
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        this.ui.removeCallbacks(this.ticker);
        if (this.cities != null && !this.cities.isEmpty()) {
            Prefs.get(this).setCurrentIndex(this.index);
            Prefs.get(this).setCurrentKey(this.cities.get(this.index).key());
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.locator != null) {
            this.locator.stop();
        }
        if (this.breatheAnim != null) {
            this.breatheAnim.cancel();
        }
        if (this.headerTintAnim != null) {
            this.headerTintAnim.cancel();
        }
        this.ui.removeCallbacks(this.ticker);
        // 待弹的成功提示跟着页面一起作废，别在已销毁的页面里弹提示条
        this.ui.removeCallbacks(this.locateBeat);
        super.onDestroy();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void switchCity(int i) {
        if (this.cities.size() <= 1 || this.switching) {
            return;
        }
        transitionTo(((this.index + i) + this.cities.size()) % this.cities.size(), i);
    }

    /**
     * 换城统一入口：先截图当前页，再渲染新城市，两张"纸"同步平移。
     * 左右滑动、从城市页返回都走这里，方向由调用方决定。
     */
    private void transitionTo(final int i, final int i2) {
        if (this.switching) {
            applyIndex(i);
            showCity();
            return;
        }
        int width = this.root.getWidth();
        int height = this.root.getHeight();
        Bitmap bitmapCreateBitmap = null;
        if (width > 0 && height > 0) {
            try {
                bitmapCreateBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                this.root.draw(new Canvas(bitmapCreateBitmap));
            } catch (Throwable th) {
                bitmapCreateBitmap = null;
            }
        }
        applyIndex(i);
        if (bitmapCreateBitmap == null) {
            showCity();
            return;
        }
        // 旧页：整屏截图；新页：真实视图从侧面平移进入，两张"纸"同步平移
        final Bitmap bitmapOld = bitmapCreateBitmap;
        final ImageView sheet = new ImageView(this);
        sheet.setImageBitmap(bitmapOld);
        sheet.setScaleType(ImageView.ScaleType.FIT_XY);
        this.root.addView(sheet, new FrameLayout.LayoutParams(width, height));
        final float shift = width * i2;
        // 先掐掉内容层可能在跑的动画，避免平移被别的属性带着变调
        this.content.animate().cancel();
        this.content.setAlpha(1.0f);
        this.content.setTranslationX(shift);
        if (this.headerBar != null) {
            this.headerBar.setTranslationX(shift);
        }
        showCity();
        this.switching = true;
        DecelerateInterpolator decelerateInterpolator = new DecelerateInterpolator(1.4f);
        sheet.animate().translationX(-shift).setDuration(320L).setInterpolator(decelerateInterpolator).withEndAction(new Runnable() { // from class: com.lumina.weather.MainActivity.5
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.root.removeView(sheet);
                bitmapOld.recycle();
                MainActivity.this.switching = false;
            }
        }).start();
        this.content.animate().translationX(0.0f).setDuration(320L).setInterpolator(decelerateInterpolator).start();
        if (this.headerBar != null) {
            this.headerBar.animate().translationX(0.0f).setDuration(320L).setInterpolator(decelerateInterpolator).start();
        }
    }

    private void applyIndex(int i) {
        // 用户主动切过城市：此后定位结果不再抢走当前页，只置顶静默更新
        this.userNavigated = true;
        this.index = i;
        Prefs prefs = Prefs.get(this);
        prefs.setCurrentIndex(i);
        prefs.setCurrentKey(this.cities.get(i).key());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showCity() {
        this.emptyMode = false;
        if (this.cities.isEmpty()) {
            showEmptyState();
            return;
        }
        if (this.index < 0 || this.index >= this.cities.size()) {
            this.index = 0;
        }
        Models.City city = this.cities.get(this.index);
        Models.Bundle bundleLoadWeatherCache = Prefs.get(this).loadWeatherCache(city.key());
        if (bundleLoadWeatherCache != null) {
            this.lastFull = bundleLoadWeatherCache.fetchTime;
            render(bundleLoadWeatherCache);
            refresh(false);
        } else {
            this.placeholder = true;
            this.lastBundle = null;
            this.lastFull = 0L;
            this.tvCity.setText(displayName(city));
            this.ivLocated.setVisibility(city.located ? 0 : 8);
            this.tvTemp.setText("--°");
            this.tvCond.setText("正在获取天气…");
            this.tvFeels.setText("");
            this.tvAqi.setVisibility(8);
            // 视图改成隐藏而非销毁，复用池得以保留；视觉上与清空一致
            for (DailyRow dailyRow : this.dailyRows) {
                dailyRow.root.setVisibility(View.GONE);
            }
            for (LinearLayout linearLayout : this.detailCells) {
                linearLayout.setVisibility(View.GONE);
            }
            for (LinearLayout linearLayout2 : this.lifeCells) {
                linearLayout2.setVisibility(View.GONE);
            }
            if (this.hourlyChart != null) {
                this.hourlyChart.setHours(null, true);
            }
            // 转圈计数在 refresh 内部、确认任务真正开跑后才加：
            // 原先在 showCity 先加，定位与天气并发时 loading=true 直接返回，
            // 这次计数永远等不到配对的收尾，按钮会永久旋转
            refresh(true);
        }
    }

    /** 列表为空（首装或删光）：占位引导定位，成功后 applyLocated 建立第一城 */
    private void showEmptyState() {
        this.emptyMode = true;
        this.placeholder = true;
        this.lastBundle = null;
        this.lastFull = 0L;
        this.tvCity.setText(Tips.LOCATING);
        this.ivLocated.setVisibility(0);
        this.ivLocated.setAlpha(0.9f);
        this.tvTemp.setText("--°");
        this.tvCond.setText("正在定位你的城市…");
        this.tvFeels.setText("");
        this.tvAqi.setVisibility(8);
        for (DailyRow dailyRow : this.dailyRows) {
            dailyRow.root.setVisibility(View.GONE);
        }
        for (LinearLayout linearLayout : this.detailCells) {
            linearLayout.setVisibility(View.GONE);
        }
        for (LinearLayout linearLayout2 : this.lifeCells) {
            linearLayout2.setVisibility(View.GONE);
        }
        if (this.hourlyChart != null) {
            this.hourlyChart.setHours(null, true);
        }
    }

    /** 需要转圈的进行中流程数（占位加载 / 手动刷新 / 定位），全部结束才停 */
    private int spinCount = 0;

    private void beginSpin() {
        this.spinCount++;
        spinRefresh();
    }

    private void endSpin() {
        this.spinCount = Math.max(0, this.spinCount - 1);
        if (this.spinCount == 0) {
            stopSpin();
        }
    }

    private void spinRefresh() {
        if (this.spinAnim == null) {
            this.spinAnim = ObjectAnimator.ofFloat(this.btnRefresh, "rotation", 0.0f, 360.0f);
            this.spinAnim.setDuration(600L);
            this.spinAnim.setRepeatCount(ValueAnimator.INFINITE);
            this.spinAnim.setInterpolator(new LinearInterpolator());
        }
        if (!this.spinAnim.isStarted()) {
            this.spinAnim.start();
        }
    }

    /**
     * 停止旋转：先把这一圈平滑补完再归位。
     * 原来直接 clearAnimation()，图标会瞬间跳回 0°，看起来像卡了一下。
     */
    private void stopSpin() {
        if (this.spinAnim != null && this.spinAnim.isStarted()) {
            this.spinAnim.cancel();
        }
        float rotation = this.btnRefresh.getRotation() % 360.0f;
        if (rotation < 0.0f) {
            rotation += 360.0f;
        }
        if (rotation < 0.5f || rotation > 359.5f) {
            this.btnRefresh.setRotation(0.0f);
            return;
        }
        this.btnRefresh.setRotation(rotation);
        this.btnRefresh.animate().rotation(360.0f).setDuration(Math.max(40L, Math.round((360.0f - rotation) / 0.6f))).withEndAction(new Runnable() { // from class: com.lumina.weather.MainActivity.12
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.btnRefresh.setRotation(0.0f);
            }
        }).start();
    }

    /* 定位前显示的城市名，失败时用来还原「定位中…」 */
    private String locateNameBefore;

    /** 顶栏此刻应显示的城市名：优先用已渲染的数据，其次用列表里的城市 */
    private String currentCityName() {
        if (this.lastBundle != null && this.lastBundle.city != null) {
            return displayName(this.lastBundle.city);
        }
        if (this.cities != null && !this.cities.isEmpty() && this.index >= 0 && this.index < this.cities.size()) {
            return displayName(this.cities.get(this.index));
        }
        return "--";
    }

    /**
     * 定位中的顶栏文案：图标右边的城市名位置常驻「定位中…」，有精度就附在后面。
     * 这是原有逻辑（原先 onProgress 是空实现，写过一次就再没下文，那几秒看起来像卡住），
     * 现在由 onProgress 持续续上，与图标呼吸、底部提示条「定位中…」三处同步。
     */
    private void showLocatingText(String str) {
        if (this.tvCity == null) {
            return;
        }
        if (!this.locateTextShown) {
            // 缓存命中时定位可能几十毫秒就出结果：这时写「定位中…」只会闪一下。
            // 先压 LOCATE_TEXT_DELAY_MS，抢在这之前成功就根本不写，顶栏直接从旧城名跳到定位位置
            this.ui.removeCallbacks(this.locateTextDelay);
            this.locateTextDelay = new Runnable() { // from class: com.lumina.weather.MainActivity.14
                @Override // java.lang.Runnable
                public void run() {
                    if (MainActivity.this.locateBusy && MainActivity.this.tvCity != null) {
                        MainActivity.this.locateTextShown = true;
                        MainActivity.this.applyLocatingText(str);
                    }
                }
            };
            this.ui.postDelayed(this.locateTextDelay, LOCATE_TEXT_DELAY_MS);
            return;
        }
        applyLocatingText(str);
    }

    /** 真正把「定位中…」写到城名位置（有精度就附上精度） */
    private void applyLocatingText(String str) {
        if (this.tvCity == null) {
            return;
        }
        String text = Tips.LOCATING;
        if (Tips.isLocating(str) && str.contains(Tips.ACCURACY_MARK)) {
            text = str;
        }
        this.tvCity.animate().cancel();
        this.tvCity.setAlpha(1.0f);
        this.tvCity.setScaleX(1.0f);
        this.tvCity.setScaleY(1.0f);
        this.tvCity.setText(text);
    }

    /**
     * 定位成功的提示条：与城市页同一句「已定位到 xx」，两页共用 {@link Tips} 里的文案，不自造新句子。
     * 顶栏城市名同时落回真实城名——「已定位到」只走提示条，不占城市名位置。
     * 提示条延后一拍（LOCATE_BEAT_MS）再弹：城名先变、轻点放大收个子，然后才说话。
     * 三个变化挤在同一帧会显得"炸"，隔开一拍才有先后；这一拍是设计出来的，不是系统队列凑的。
     */
    private void notifyLocated(Models.City city) {
        if (city == null) {
            return;
        }
        String name = displayName(city);
        if (name == null || name.isEmpty()) {
            return;
        }
        final String text = Tips.LOCATED + name;
        this.ui.removeCallbacks(this.locateBeat);
        this.locateBeat = new Runnable() {
            @Override
            public void run() {
                MainActivity.this.toast(text);
            }
        };
        this.ui.postDelayed(this.locateBeat, LOCATE_BEAT_MS);
    }

    /**
     * 定位换城时城市名轻点一下（1 → 1.06 → 1）：提示条在屏幕底部，落点是顶栏的城名，
     * 给这一处一个轻微的缩放，视线才知道"变的是这里"。与 AQI 胶囊用的是同一套缩放语言。
     */
    private void pulseCityName() {
        if (this.tvCity == null) {
            return;
        }
        this.tvCity.animate().cancel();
        this.tvCity.setPivotX(this.tvCity.getWidth() / 2.0f);
        this.tvCity.setPivotY(this.tvCity.getHeight() / 2.0f);
        this.tvCity.setScaleX(1.0f);
        this.tvCity.setScaleY(1.0f);
        this.tvCity.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override // java.lang.Runnable
                    public void run() {
                        MainActivity.this.tvCity.animate().scaleX(1.0f).scaleY(1.0f)
                                .setDuration(180L).setInterpolator(new DecelerateInterpolator()).start();
                    }
                }).start();
    }

    /** 定位失败后还原顶部城市名（成功时由 showCity 重新渲染覆盖） */
    private void restoreCityName() {
        String before = this.locateNameBefore;
        if (before != null && !before.isEmpty() && !Tips.isLocating(before)) {
            this.tvCity.setText(before);
        } else if (this.cities != null && !this.cities.isEmpty() && this.index >= 0 && this.index < this.cities.size()) {
            this.tvCity.setText(currentCityName());
        }
        this.locateNameBefore = null;
    }

    private String displayName(Models.City city) {
        if (city == null) {
            return "";
        }
        if (city.located) {
            if (!city.detail.isEmpty()) {
                return city.name + city.detail;
            }
            if (city.admin != null && city.admin.endsWith("市") && !city.admin.equals(city.name)) {
                return city.admin + city.name;
            }
        }
        return city.name;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void locateHere(final boolean manual) {
        // 重入守卫：定位流程进行中（含权限弹窗挂着）重复触发直接忽略。
        // Locator.start 对 running 静默返回、权限弹窗系统也只回调一次，
        // 不挡的话 beginSpin 多计一次永远没有配对收尾，转圈会永久旋转
        if (this.locateBusy) {
            return;
        }
        if (this.locator == null) {
            this.locator = new Locator(this, new Locator.Callback() { // from class: com.lumina.weather.MainActivity.9
                @Override // com.lumina.weather.util.Locator.Callback
                public void onProgress(String str) {
                    // 进度常驻在顶栏（含精度、解析地名），与城市页定位行一致，不再一闪而过
                    MainActivity.this.showLocatingText(str);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onLocated(Models.City city) {
                    if (MainActivity.this.isFinishing()) {
                        return;
                    }
                    MainActivity.this.endLocateUi();
                    MainActivity.this.applyLocated(city, manual);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onError(String str) {
                    MainActivity.this.endLocateUi();
                    // 手动点的定位必报错；首屏停在"定位中"时失败也得说一声（用户还可滑动先看保底城市）
                    if (manual || MainActivity.this.emptyMode) {
                        MainActivity.this.toast(str);
                    }
                    // 定位失败要把「定位中…」还原回原城市名，否则顶部一直挂着定位中
                    MainActivity.this.restoreCityName();
                }
            });
        }
        // 上一轮还没弹出来的成功提示先撤掉，否则连点两次定位会弹出上一次的结果
        this.ui.removeCallbacks(this.locateBeat);
        // 点下定位先给反馈：顶栏直接写「定位中…」，之后由 onProgress 持续刷新，
        // 图标同时呼吸脉动。反查地名在网络不顺时要等几秒，只有转圈和脉动太隐蔽
        this.locateNameBefore = this.tvCity.getText().toString();
        showLocatingText(Tips.LOCATING);
        this.locateBusy = true;
        beginSpin();
        startBreathe();
        // 提示条复用城市页那句，不再另造文案；三处（呼吸、城名位、提示条）同时给信号
        this.toastProcess(Tips.LOCATING);
        this.locator.start();
    }

    /**
     * 定位图标的呼吸脉动：保持全亮，缩放 1 → 0.85 → 1 缓慢往复，像"工作中"的心跳。
     * 原先是 alpha 压到 0.4 的变暗，深色底上像图标被禁用了，语义是负向的。
     */
    private void startBreathe() {
        this.ivLocated.setAlpha(0.9f);
        if (this.breatheAnim == null) {
            this.breatheAnim = ObjectAnimator.ofPropertyValuesHolder(this.ivLocated,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 0.85f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 0.85f));
            this.breatheAnim.setDuration(600L);
            this.breatheAnim.setRepeatCount(ValueAnimator.INFINITE);
            this.breatheAnim.setRepeatMode(ValueAnimator.REVERSE);
            this.breatheAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        }
        this.ivLocated.setScaleX(1.0f);
        this.ivLocated.setScaleY(1.0f);
        this.breatheAnim.start();
    }

    private void endLocateUi() {
        this.locateBusy = false;
        // 撤掉还没跑的「定位中…」：定位已经结束，再让它落地就会盖掉刚写上的真实城名
        this.ui.removeCallbacks(this.locateTextDelay);
        this.locateTextShown = false;
        if (this.breatheAnim != null) {
            this.breatheAnim.cancel();
        }
        this.ivLocated.setScaleX(1.0f);
        this.ivLocated.setScaleY(1.0f);
        this.ivLocated.setAlpha(0.9f);
        endSpin();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyLocated(final Models.City city, final boolean manual) {
        applyLocatedInner(city, manual, 0);
    }

    private void applyLocatedInner(final Models.City city, final boolean manual, final int retry) {
        if (this.switching && retry < 3) {
            // 切城平移动画进行中，内容层正在被截图盖着；此刻落定位结果会在两张"纸"之间闪换。
            // 等动画结束后再应用；重试封顶 3 次——若 switching 因动画被取消等原因卡死，
            // 兜底强切（最多闪一帧），好过定位结果和提示一起被无限吞掉
            this.btnRefresh.postDelayed(new Runnable() { // from class: com.lumina.weather.MainActivity.11
                @Override // java.lang.Runnable
                public void run() {
                    if (!MainActivity.this.isFinishing()) {
                        applyLocatedInner(city, manual, retry + 1);
                    }
                }
            }, 360L);
            return;
        }
        this.cities = Prefs.get(this).getCities();
        int i = -1;
        for (int i2 = 0; i2 < this.cities.size(); i2++) {
            if (this.cities.get(i2).located) {
                i = i2;
                break;
            }
        }
        Models.City cityOld;
        boolean zExisted = i >= 0;
        if (zExisted) {
            // 定位城恒在首位，原位更新数据即可
            cityOld = this.cities.get(i);
            this.cities.set(i, city);
        } else {
            // 定位城独占槽位不占手动名额。老版本数据可能已有 10 个手动城（当时上限按总数算），
            // 定位城必须先挤掉一个再进，否则总数 11 会在下次读取时被截断，静默丢掉末尾城市
            cityOld = null;
            // 定位城只与前一个定位城竞争，不挤手动城市：名单额由 getCities 收敛
            this.cities.add(0, city);
        }
        Prefs prefs = Prefs.get(this);
        prefs.saveCities(this.cities);
        if (cityOld != null && !cityOld.key().equals(city.key())) {
            prefs.clearWeatherCache(cityOld.key());
        }
        // 静默保位：用户主动切过城市后，定位结果只在列表里置顶，不抢走当前页。
        // 强切只发生在手动定位，或用户还没动过（首装/删光后进来就该看定位城）
        if (!manual && (zExisted || this.userNavigated)) {
            // 定位城坐标微调会让 key 变化：currentKey 若还指着旧定位城要跟上，否则悬空
            if (cityOld != null && !cityOld.key().equals(city.key()) && prefs.getCurrentKey().equals(cityOld.key())) {
                prefs.setCurrentKey(city.key());
            }
            boolean onLocatedPage = this.index == 0 && this.cities.get(0).located;
            if (onLocatedPage && cityOld != null && this.lastBundle != null && this.lastBundle.city != null && this.lastBundle.city.key().equals(cityOld.key())) {
                showCity();
            }
            // 正在看的就是定位城：顶栏落回「定位位置」本身，成功提示条另说。
            // 这条路径原先直接 return，既不回填城名也不给任何反馈，顶栏就永远停在「定位中…」
            if (onLocatedPage) {
                this.tvCity.setText(displayName(this.cities.get(0)));
                this.locateNameBefore = null;
                notifyLocated(city);
            } else {
                // 正在看别的城市：不抢页，但顶栏要回到当前城名（否则停在「定位中…」），
                // 定位成功的提示条照常给——用户点的是定位，总得知道结果
                this.tvCity.setText(currentCityName());
                this.locateNameBefore = null;
                notifyLocated(city);
            }
            return;
        }
        // 进 App 就在定位城：无论自动手动都落位显示。
        // 反馈（城市名轻点 + toast）只留给手动定位与定位城首次建立
        if (zExisted && i != 0) {
            // 老版本数据把定位城插在第 2 位、拖动也可能让它离开首位：
            // 不挪回首位的话下面 index=0 会落到别的城市上，显示与定位城对不上
            this.cities.remove(i);
            this.cities.add(0, city);
            prefs.saveCities(this.cities);
        }
        this.index = 0;
        prefs.setCurrentIndex(0);
        prefs.setCurrentKey(city.key());
        this.lastBundle = null;
        this.lastFull = 0L;
        this.tickPauseUntil = 0L;
        // 定位流程的转圈已在 endLocateUi 收尾，这里不再重复停
        this.suppressFadeIn = true;
        showCity();
        this.suppressFadeIn = false;
        // 反馈交给底部提示条「已定位到 XX」（与城市页同句），城名再轻点一下做定位落点提示；
        // 顶栏城市名不再被提示文案占用，始终是真实的城市名
        this.locateNameBefore = null;
        if (!zExisted) {
            pulseCityName();
        }
        notifyLocated(city);
    }

    /**
     * 顶栏横幅底色跟着天气走。原先写死 #0F1A2E，晴天雨天都是同一块深蓝，与背后整屏天空割裂；
     * 现在取天空顶部色压暗一档，换天气时 600ms 渐变过去（与 SkyView 的换色同节奏）。
     */
    private void tintHeader(int iType, boolean zDay) {
        final int target = SkyView.bannerColor(iType, zDay);
        if (target == this.headerTint) {
            return;
        }
        if (this.headerTintAnim != null) {
            this.headerTintAnim.cancel();
            applyHeaderTint(this.headerTint);
        }
        final int from = this.headerTint;
        this.headerTint = target;
        final ArgbEvaluator argbEvaluator = new ArgbEvaluator();
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        valueAnimatorOfFloat.setDuration(600L);
        valueAnimatorOfFloat.setInterpolator(new DecelerateInterpolator());
        valueAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.MainActivity.13
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                applyHeaderTint(((Integer) argbEvaluator.evaluate(valueAnimator.getAnimatedFraction(), Integer.valueOf(from), Integer.valueOf(target))).intValue());
            }
        });
        this.headerTintAnim = valueAnimatorOfFloat;
        valueAnimatorOfFloat.start();
    }

    /**
     * 把天气色刷进顶栏渐变，并重放滚动决定的透明度。
     * GradientDrawable 的 setColors 会按新色的 alpha 重算，不补一句 setAlpha
     * 就会把「首屏隐藏」这条打回原形——上一版用 ColorDrawable 时正是栽在这里。
     * 竖向三段：上段实色压住状态栏，中段略透让内容隐约透出，下段接近全透与天空融成一体。
     *
     * 三段的实度（2026-10-28 调整）：原为 255/200/110，中段 78%、下段 43%，
     * 下段已经接近半透，和天空糊成一片，看起来像"没压住"。改为 255/224/150
     * （100% / 88% / 59%）：中段明显更实，下段仍留过渡，不至于把天空拦腰切断。
     */
    private void applyHeaderTint(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        this.headerBg.setColors(new int[]{
                Color.argb(255, r, g, b),
                Color.argb(224, r, g, b),
                Color.argb(150, r, g, b)});
        this.headerBg.setAlpha(this.headerAlpha);
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        if (this.locator == null || !this.locator.onRequestPermissionsResult(i, iArr)) {
            super.onRequestPermissionsResult(i, strArr, iArr);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refresh(boolean z) {
        // "定位中"空态下刷新按钮的转圈代表定位流程本身，不绕过定位去拉保底城市的天气
        if (this.emptyMode) {
            return;
        }
        if (this.cities.isEmpty() || this.index < 0 || this.index >= this.cities.size()) {
            return;
        }
        if (!this.loading) {
            final Models.City city = this.cities.get(this.index);
            this.loading = true;
            if (z) {
                beginSpin();
            }
            new Thread(new Runnable() { // from class: com.lumina.weather.MainActivity.6
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        final Models.Bundle bundleFetch = WeatherApi.fetch(city);
                        Prefs.get(MainActivity.this).saveWeatherCache(city.key(), bundleFetch);
                        MainActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.MainActivity.6.1
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.loading = false;
                                MainActivity.this.lastFull = System.currentTimeMillis();
                                MainActivity.this.tickPauseUntil = System.currentTimeMillis() + 21000;
                                MainActivity.this.endSpin();
                                if (((Models.City) MainActivity.this.cities.get(MainActivity.this.index)).key().equals(city.key())) {
                                    MainActivity.this.render(bundleFetch);
                                } else {
                                    MainActivity.this.refresh(false);
                                }
                            }
                        });
                    } catch (Exception e) {
                        MainActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.MainActivity.6.2
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.loading = false;
                                MainActivity.this.lastFull = System.currentTimeMillis();
                                MainActivity.this.endSpin();
                                if (Prefs.get(MainActivity.this).loadWeatherCache(city.key()) == null) {
                                    MainActivity.this.toast("网络异常，无法获取天气数据");
                                    if (((Models.City) MainActivity.this.cities.get(MainActivity.this.index)).key().equals(city.key())) {
                                        MainActivity.this.tvCond.setText("获取失败，请检查网络");
                                        MainActivity.this.tvAqi.setVisibility(8);
                                    }
                                } else {
                                    MainActivity.this.toast("网络异常，显示缓存数据");
                                }
                            }
                        });
                    }
                }
            }).start();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void tick() {
        if (!isFinishing() && this.cities != null && !this.cities.isEmpty()) {
            updateDateLine();
            long jCurrentTimeMillis = System.currentTimeMillis();
            if (jCurrentTimeMillis >= this.tickPauseUntil && !this.loading && !this.softLoading) {
                if (this.lastBundle != null && jCurrentTimeMillis - this.lastFull <= FULL_MS) {
                    softRefresh(this.cities.get(this.index));
                } else {
                    refresh(false);
                }
            }
        }
    }

    private void softRefresh(final Models.City city) {
        if (!this.softLoading) {
            this.softLoading = true;
            new Thread(new Runnable() { // from class: com.lumina.weather.MainActivity.7
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        final Models.Current currentFetchCurrent = WeatherApi.fetchCurrent(city);
                        MainActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.MainActivity.7.1
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.softLoading = false;
                                if (!currentFetchCurrent.time.isEmpty() && ((Models.City) MainActivity.this.cities.get(MainActivity.this.index)).key().equals(city.key())) {
                                    if (MainActivity.this.lastBundle == null) {
                                        MainActivity.this.refresh(false);
                                        return;
                                    }
                                    if (currentFetchCurrent.visibility <= 0.0d) {
                                        currentFetchCurrent.visibility = MainActivity.this.lastBundle.current.visibility;
                                    }
                                    boolean zSameCurrent = MainActivity.this.sameCurrent(MainActivity.this.lastBundle.current, currentFetchCurrent);
                                    MainActivity.this.lastBundle.current = currentFetchCurrent;
                                    MainActivity.this.lastBundle.fetchTime = System.currentTimeMillis();
                                    if (zSameCurrent) {
                                        MainActivity.this.updateFooter(MainActivity.this.lastBundle.fetchTime);
                                    } else {
                                        MainActivity.this.renderHeader(MainActivity.this.lastBundle);
                                        MainActivity.this.renderDetails(MainActivity.this.lastBundle);
                                        // 生活指数同样依赖温度、湿度、天气码，不跟着刷会停在旧值
                                        MainActivity.this.renderLife(MainActivity.this.lastBundle);
                                    }
                                }
                            }
                        });
                    } catch (Exception e) {
                        MainActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.MainActivity.7.2
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.softLoading = false;
                                MainActivity.this.tickPauseUntil = System.currentTimeMillis() + 30000;
                            }
                        });
                    }
                }
            }).start();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    private static <T extends View> T findByType(View view, Class<T> cls) {
        if (view == null) {
            return null;
        }
        if (!cls.isInstance(view)) {
            if (view instanceof ViewGroup) {
                ViewGroup viewGroup = (ViewGroup) view;
                for (int i = 0; i < viewGroup.getChildCount(); i++) {
                    T t = (T) findByType(viewGroup.getChildAt(i), cls);
                    if (t != null) {
                        return t;
                    }
                }
            }
            return null;
        }
        return (T) view;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void render(Models.Bundle bundle) {
        boolean z = this.placeholder;
        this.placeholder = false;
        this.emptyMode = false;
        // 同城刷新才让图表从旧值过渡；换城时视图是复用的，从上一城的值渐变过来会错
        boolean zSameCity = this.lastBundle != null && this.lastBundle.city != null && bundle.city != null && this.lastBundle.city.key().equals(bundle.city.key());
        this.lastBundle = bundle;
        renderHeader(bundle);
        if (this.hourlyChart != null) {
            this.hourlyChart.setHours(bundle.hours, bundle.current.isDay, zSameCity);
        }
        renderDaily(bundle, zSameCity);
        renderDetails(bundle);
        renderSun(bundle, zSameCity);
        renderLife(bundle);
        if (z) {
            fadeContentIn(0.55f);
        }
    }

    /** 内容出现的唯一入口：占位态切到真实数据时淡入，定位闪动那一次跳过 */
    private void fadeContentIn(float f) {
        if (this.suppressFadeIn) {
            this.suppressFadeIn = false;
            this.content.setAlpha(1.0f);
            return;
        }
        if (this.switching) {
            // 平移动画正占用同一个 ViewPropertyAnimator，此时插 alpha 会改掉它的时长
            this.content.setAlpha(1.0f);
            return;
        }
        this.content.setAlpha(f);
        this.content.animate().alpha(1.0f).setDuration(200L).setInterpolator(new DecelerateInterpolator()).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean sameCurrent(Models.Current current, Models.Current current2) {
        return current != null && current2 != null && Math.round(current.temp) == Math.round(current2.temp) && Math.round(current.feelsLike) == Math.round(current2.feelsLike) && current.humidity == current2.humidity && Math.round(current.pressure) == Math.round(current2.pressure) && Math.round(current.cloudCover) == Math.round(current2.cloudCover) && Math.round(current.windSpeed) == Math.round(current2.windSpeed) && current.windDir == current2.windDir && current.weatherCode == current2.weatherCode && current.isDay == current2.isDay && Math.round(current.visibility * 10.0d) == Math.round(current2.visibility * 10.0d);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateFooter(long j) {
        this.tvFooter.setText("数据来源 Open-Meteo · 更新于 " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(j)) + " · 左右滑动切换城市");
    }

    private void updateDateLine() {
        Date date = new Date();
        Calendar calendar = Calendar.getInstance();
        String str = calendar.get(1) + "年" + (calendar.get(2) + 1) + "月" + calendar.get(5) + "日 " + WEEK_NAMES[calendar.get(7) - 1] + " · " + Lunar.text(date);
        if (!str.equals(this.lastDateLine)) {
            this.lastDateLine = str;
            this.tvDate.setText(str);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renderHeader(Models.Bundle bundle) {
        Models.Current current = bundle.current;
        int iType = WCode.type(current.weatherCode);
        if (this.sky != null) {
            this.sky.setWeather(iType, current.isDay);
        }
        // 顶栏横幅与天空同色系，随天气/昼夜一起变
        tintHeader(iType, current.isDay);
        this.tvCity.setText(displayName(bundle.city));
        this.ivLocated.setVisibility(bundle.city.located ? 0 : 8);
        // 是否定位城会随切城变化：可见性一变，热区就得重新铺一次
        expandLocateHitArea();
        this.tvTemp.setText(Math.round(current.temp) + "°");
        String str = "";
        if (!bundle.days.isEmpty()) {
            Models.Daily daily = bundle.days.get(0);
            str = "  ↑" + Math.round(daily.tMax) + "° ↓" + Math.round(daily.tMin) + "°";
        }
        this.tvCond.setText(WCode.text(current.weatherCode) + str);
        this.tvFeels.setText("体感 " + Math.round(current.feelsLike) + "° · " + Units.windDir(current.windDir) + " " + Units.windLevel(current.windSpeed));
        if (this.ivBigIcon != null) {
            this.ivBigIcon.setIcon(iType, current.isDay, true);
        }
        if (bundle.aqi.usAqi >= 0.0d) {
            boolean z2 = this.tvAqi.getVisibility() != 0;
            this.tvAqi.setVisibility(0);
            int iAqiColor = Units.aqiColor(bundle.aqi.usAqi);
            this.tvAqi.setText("AQI " + Math.round(bundle.aqi.usAqi) + " · " + Units.aqiText(bundle.aqi.usAqi));
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setCornerRadius(dp(12.0f));
            gradientDrawable.setColor(Color.argb(60, Color.red(iAqiColor), Color.green(iAqiColor), Color.blue(iAqiColor)));
            gradientDrawable.setStroke((int) dp(1.0f), iAqiColor);
            this.tvAqi.setBackground(gradientDrawable);
            if (z2) {
                // 只在从无到有时淡入放大，数值刷新不重播
                this.tvAqi.setAlpha(0.0f);
                this.tvAqi.setScaleX(0.9f);
                this.tvAqi.setScaleY(0.9f);
                this.tvAqi.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(160L).setInterpolator(new DecelerateInterpolator()).start();
            }
        } else {
            this.tvAqi.setVisibility(8);
        }
        updateFooter(bundle.fetchTime);
    }

    private void renderDaily(Models.Bundle bundle, boolean animate) {
        int iNeed = bundle.days.size();
        double dMin = Double.MAX_VALUE;
        double dMax = -1.7976931348623157E308d;
        for (Models.Daily daily : bundle.days) {
            dMin = Math.min(dMin, daily.tMin);
            dMax = Math.max(dMax, daily.tMax);
        }
        if (this.dailyRows.size() < iNeed) {
            LayoutInflater layoutInflaterFrom = LayoutInflater.from(this);
            while (this.dailyRows.size() < iNeed) {
                View viewInflate = layoutInflaterFrom.inflate(R.layout.item_daily, (ViewGroup) this.dailyList, false);
                DailyRow dailyRow = new DailyRow();
                dailyRow.root = viewInflate;
                dailyRow.date = (TextView) viewInflate.findViewById(R.id.tvDate);
                dailyRow.cond = (TextView) viewInflate.findViewById(R.id.tvCond);
                dailyRow.tMin = (TextView) viewInflate.findViewById(R.id.tvMin);
                dailyRow.tMax = (TextView) viewInflate.findViewById(R.id.tvMax);
                dailyRow.icon = (WeatherIconView) viewInflate.findViewById(R.id.ivIcon);
                dailyRow.bar = (TempBarView) viewInflate.findViewById(R.id.tempBar);
                this.dailyList.addView(viewInflate);
                this.dailyRows.add(dailyRow);
            }
        }
        String str = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        for (int i = 0; i < this.dailyRows.size(); i++) {
            DailyRow dailyRow2 = this.dailyRows.get(i);
            if (i >= iNeed) {
                dailyRow2.root.setVisibility(View.GONE);
                continue;
            }
            Models.Daily daily2 = bundle.days.get(i);
            dailyRow2.root.setVisibility(View.VISIBLE);
            dailyRow2.date.setText(dayLabel(daily2.date, str, i));
            dailyRow2.cond.setText(WCode.text(daily2.code));
            dailyRow2.tMin.setText(Math.round(daily2.tMin) + "°");
            dailyRow2.tMax.setText(Math.round(daily2.tMax) + "°");
            dailyRow2.icon.setIcon(WCode.type(daily2.code), true, false);
            dailyRow2.bar.setData(daily2.tMin, daily2.tMax, dMin, dMax, animate);
        }
    }

    private String dayLabel(String str, String str2, int i) {
        if (str.equals(str2)) {
            return "今天";
        }
        if (i == 1) {
            return "明天";
        }
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(str);
            String str3 = new SimpleDateFormat("E", Locale.CHINESE).format(date);
            String str4 = new SimpleDateFormat("M/d", Locale.getDefault()).format(date);
            return i < 7 ? str3 + " " + str4 : str4;
        } catch (Exception e) {
            return str;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renderDetails(Models.Bundle bundle) {
        String[][] strArr = new String[6][];
        strArr[0] = new String[]{"湿度", bundle.current.humidity + "%"};
        strArr[1] = new String[]{"体感温度", Math.round(bundle.current.feelsLike) + "°"};
        strArr[2] = new String[]{"气压", Math.round(bundle.current.pressure) + " hPa"};
        String[] strArr2 = new String[2];
        strArr2[0] = "能见度";
        strArr2[1] = bundle.current.visibility > 0.0d ? String.format(Locale.getDefault(), "%.1f km", Double.valueOf(bundle.current.visibility)) : "--";
        strArr[3] = strArr2;
        strArr[4] = new String[]{"云量", Math.round(bundle.current.cloudCover) + "%"};
        strArr[5] = new String[]{"风", Units.windDir(bundle.current.windDir) + " " + Units.windLevel(bundle.current.windSpeed)};
        fillGrid(this.detailGrid, this.detailCells, strArr);
    }

    private void renderSun(Models.Bundle bundle, boolean animate) {
        if (this.sunPath != null && !bundle.days.isEmpty()) {
            Models.Daily daily = bundle.days.get(0);
            this.sunPath.setData(daily.sunrise, daily.sunset, bundle.current.time, animate);
        }
    }

    private void renderLife(Models.Bundle bundle) {
        Models.Daily daily = bundle.days.isEmpty() ? new Models.Daily() : bundle.days.get(0);
        String[][] strArr = {new String[]{"穿衣", Units.dressIndex(bundle.current.temp)}, new String[]{"紫外线", Units.uvIndex(daily.uvMax)}, new String[]{"洗车", Units.carWashIndex(daily.precipProbMax, daily.code)}, new String[]{"运动", Units.sportIndex(bundle.current.weatherCode, bundle.aqi.usAqi, bundle.current.temp)}, new String[]{"感冒", Units.coldIndex(daily.tMax, daily.tMin)}, new String[]{"舒适度", Units.comfortIndex(bundle.current.temp, bundle.current.humidity)}};
        fillGrid(this.lifeGrid, this.lifeCells, strArr);
    }

    /**
     * 两排格子复用同一批视图：格子数固定，首次建好后只更新数值。
     * 标题与结构不再变动，样式仍由 makeGridCell 决定，和原先逐个新建等价。
     */
    private void fillGrid(GridLayout gridLayout, ArrayList<LinearLayout> arrayList, String[][] strArr) {
        if (arrayList.size() != strArr.length) {
            gridLayout.removeAllViews();
            arrayList.clear();
            for (String[] strArr2 : strArr) {
                LinearLayout linearLayoutMakeGridCell = makeGridCell(strArr2[0]);
                gridLayout.addView(linearLayoutMakeGridCell);
                arrayList.add(linearLayoutMakeGridCell);
            }
        }
        for (int i = 0; i < strArr.length; i++) {
            LinearLayout linearLayout = arrayList.get(i);
            linearLayout.setVisibility(View.VISIBLE);
            ((TextView) linearLayout.getChildAt(0)).setText(strArr[i][0]);
            ((TextView) linearLayout.getChildAt(1)).setText(strArr[i][1]);
        }
    }

    private LinearLayout makeGridCell(String str) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int iDp = (int) dp(8.0f);
        linearLayout.setPadding(0, iDp, 0, iDp);
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(2, 12.0f);
        textView.setTextColor(Color.argb(150, 255, 255, 255));
        linearLayout.addView(textView);
        TextView textView2 = new TextView(this);
        textView2.setTextSize(2, 16.0f);
        textView2.setTextColor(-1);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = (int) dp(2.0f);
        textView2.setLayoutParams(layoutParams);
        linearLayout.addView(textView2);
        GridLayout.LayoutParams layoutParams2 = new GridLayout.LayoutParams();
        layoutParams2.width = 0;
        layoutParams2.columnSpec = GridLayout.spec(Integer.MIN_VALUE, 1.0f);
        layoutParams2.bottomMargin = (int) dp(4.0f);
        linearLayout.setLayoutParams(layoutParams2);
        return linearLayout;
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    /**
     * 定位图标的点击热区：18dp 的图标指尖很难踩准，扩到 44dp（Material 最小触控尺寸）。
     * TouchDelegate 只放大可点区域，不动布局——图标与城市名的位置、间距一个像素都不变。
     * 委托挂在父容器上，矩形用父坐标（getHitRect 正好是父坐标）；越界的部分会被父容器裁掉，
     * 所以再往父边界内收一次。图标处于 GONE（当前不是定位城）时撤掉委托，
     * 免得那块区域还能误触发定位。
     */
    private void expandLocateHitArea() {
        final View icon = this.ivLocated;
        if (icon == null) {
            return;
        }
        final View parent = icon.getParent() instanceof View ? (View) icon.getParent() : null;
        if (parent == null) {
            return;
        }
        // 等一次布局：创建时图标可能还没量出尺寸
        parent.post(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (icon.getVisibility() != View.VISIBLE || icon.getWidth() <= 0 || icon.getHeight() <= 0) {
                    parent.setTouchDelegate(null);
                    return;
                }
                Rect rect = new Rect();
                icon.getHitRect(rect);
                int edge = (int) dp(44.0f);
                int dx = Math.max(0, (edge - rect.width()) / 2);
                int dy = Math.max(0, (edge - rect.height()) / 2);
                rect.inset(-dx, -dy);
                if (rect.left < 0) {
                    rect.left = 0;
                }
                if (rect.top < 0) {
                    rect.top = 0;
                }
                if (rect.right > parent.getWidth()) {
                    rect.right = parent.getWidth();
                }
                if (rect.bottom > parent.getHeight()) {
                    rect.bottom = parent.getHeight();
                }
                parent.setTouchDelegate(new TouchDelegate(rect, icon));
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(String str) {
        showToast(str, false);
    }

    /**
     * 过程性提示（目前只有「定位中…」）：它只是"正在进行"的临时状态，随时可以被下一条顶掉，
     * 否则 LENGTH_SHORT 占屏 2 秒，「已定位到 XX」只能排在后面，提示条永远落后于城名。
     */
    private void toastProcess(String str) {
        showToast(str, true);
    }

    /**
     * 只有「过程性提示」允许被取消，错误与结果提示永远不撤——宁可排队最多 2 秒，也不让
     * 「未授予定位权限」「网络异常」这类话被后一条盖掉。定位成功的提示条延后一拍才弹，
     * 若这期间来了网络错误，无条件 cancel 会把错误直接吞掉，这条规则正是为它设的。
     */
    private void showToast(String str, boolean process) {
        if (this.lastToast != null && this.lastToastIsProcess) {
            this.lastToast.cancel();
        }
        this.lastToast = Toast.makeText(this, str, Toast.LENGTH_SHORT);
        this.lastToastIsProcess = process;
        this.lastToast.show();
    }
}
