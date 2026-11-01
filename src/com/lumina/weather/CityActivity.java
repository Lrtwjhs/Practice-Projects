/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.util.CityDB;
import com.lumina.weather.util.Locator;
import com.lumina.weather.util.ShiftMath;
import com.lumina.weather.util.Tips;
import java.util.ArrayList;
import java.util.Iterator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class CityActivity extends Activity {
    private ArrayList<Models.City> cities;
    private LinearLayout cityList;
    /* 城市列表所在的外层滚动容器。布局里 ScrollView > LinearLayout > cityList，
       cityList 的直接父容器是 LinearLayout 而非 ScrollView，不能用 getParent() 取 */
    private ScrollView cityScroll;
    private EditText etSearch;
    private Runnable pendingSearch;
    private LinearLayout searchList;
    private TextView tvLocate;
    private TextView tvMyHeader;
    private TextView tvSearchHeader;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Handler debounce = new Handler(Looper.getMainLooper());
    private Locator locator;
    /* 定位流程进行中（含权限弹窗挂着）：重复触发直接忽略，与主页定位同一套守卫 */
    private boolean locateBusy = false;
    /* 上一条提示条与它的性质：只有「过程性」提示（定位中…）允许被下一条顶掉，其余宁可排队也不丢 */
    private Toast lastToast;
    private boolean lastToastIsProcess = false;
    /* 收起动画的 180ms 里数据已变、界面未变，期间不再接受删除，避免按旧索引误删 */
    private boolean removing = false;
    /* 长按拖动排序：定位城固定在首位，其余行可拖动，松手保存 */
    private boolean dragging = false;
    /* 松手落位动画进行中：此间不再接受长按/触摸，避免二次进入拖动 */
    private boolean dropping = false;
    private View dragView;
    private int dragIndex = -1;
    /* 松手时落位目标（手指所指向的行），拖动全程只记不改，松手才真正重排 */
    private int dragTarget = -1;
    private float rowDownY;
    /* 按下时手指到行中心的距离。拖动中「手指位置 + 此偏移」即行中心，判定不再逐格滞后 */
    private float dragGrabOffset;
    /* 拖动起点：按下时的手指 Y 与当时的滚动位置。位移按「手指位移 + 滚动差」算绝对量，
       逐帧累加会因为滚动来回而漂移，行会越拖越偏 */
    private float dragDownRawY;
    private int dragScroll0;
    /* 相邻两行的间距（行高 + 外边距）。让位时其他行按它整体平移一格 */
    private int rowStep;
    /* 内容区自动滚动：-1 上 / 1 下 / 0 停，逐帧推进代替 60ms 一次的 scrollBy 跳步 */
    private int edgeDir;
    private boolean edgeRunning;
    private int edgeDepth;
    /* 贴边持续的帧数：贴得越久滚得越快，避免"贴住半天不动"的迟滞感 */
    private int edgeTicks;
    private float lastRawY;
    /* 复用的取坐标数组，拖动中每帧都要用，避免频繁分配 */
    private final int[] tmpLoc = new int[2];

    /** 拖动中的行跟手；未拖动时按下只做记录，事件放行给长按与点击 */
    private final View.OnTouchListener rowTouch = new View.OnTouchListener() { // from class: com.lumina.weather.CityActivity.6
        @Override // android.view.View.OnTouchListener
        public boolean onTouch(View view, MotionEvent motionEvent) {
            if (!CityActivity.this.dragging) {
                if (motionEvent.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    CityActivity.this.rowDownY = motionEvent.getRawY();
                }
                return false;
            }
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == MotionEvent.ACTION_MOVE) {
                CityActivity.this.onDragMove(motionEvent.getRawY());
                return true;
            }
            if (actionMasked != MotionEvent.ACTION_UP && actionMasked != MotionEvent.ACTION_CANCEL) {
                return true;
            }
            CityActivity.this.endDrag();
            return true;
        }
    };

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        CrashGuard.install(this);
        getWindow().getDecorView().setSystemUiVisibility(1280);
        setContentView(R.layout.activity_city);
        this.etSearch = (EditText) findViewById(R.id.etSearch);
        this.searchList = (LinearLayout) findViewById(R.id.searchList);
        this.cityList = (LinearLayout) findViewById(R.id.cityList);
        this.cityScroll = (ScrollView) findViewById(R.id.cityScroll);
        this.tvSearchHeader = (TextView) findViewById(R.id.tvSearchHeader);
        this.tvMyHeader = (TextView) findViewById(R.id.tvMyHeader);
        this.tvLocate = (TextView) findViewById(R.id.tvLocate);
        this.cities = Prefs.get(this).getCities();
        // 预热本地城市库：392 条解析挪到页面打开时，首次输入零等待
        CityDB.preload();
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                CityActivity.this.finish();
            }
        });
        findViewById(R.id.locateRow).setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                CityActivity.this.locate();
            }
        });
        this.etSearch.addTextChangedListener(new TextWatcher() { // from class: com.lumina.weather.CityActivity.3
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                final String strTrim = editable.toString().trim();
                // 空输入：取消一切待执行任务，直接回到「我的城市」
                if (strTrim.isEmpty()) {
                    CityActivity.this.cancelPendingSearch();
                    CityActivity.this.showSearch(null);
                    return;
                }
                // 本地库微秒级，立即检索即时反馈；命中即取消网络防抖，不让旧网络结果覆盖
                final ArrayList<Models.City> local = CityDB.search(strTrim);
                if (!local.isEmpty()) {
                    CityActivity.this.cancelPendingSearch();
                    CityActivity.this.showSearch(local);
                    return;
                }
                // 本地无结果 → 400ms 防抖后走网络兜底（区县/乡镇/国外地名）
                CityActivity.this.cancelPendingSearch();
                CityActivity.this.pendingSearch = new Runnable() { // from class: com.lumina.weather.CityActivity.3.2
                    @Override // java.lang.Runnable
                    public void run() {
                        CityActivity.this.doSearch(strTrim);
                    }
                };
                CityActivity.this.debounce.postDelayed(CityActivity.this.pendingSearch, 400L);
            }
        });
        renderCities();
    }

    private void renderCities() {
        if (this.dragging || this.dropping) {
            // 拖动中/落位动画中被外部重建（如定位回调）：先静默收手，别让后续操作落在已失效的行上
            cancelDragQuiet();
        }
        this.cityList.removeAllViews();
        this.tvMyHeader.setText("我的城市 · " + this.cities.size() + "/" + Prefs.MAX_CITIES);
        LayoutInflater layoutInflaterFrom = LayoutInflater.from(this);
        for (int i = 0; i < this.cities.size(); i++) {
            Models.City city = this.cities.get(i);
            View viewInflate = layoutInflaterFrom.inflate(R.layout.item_city, (ViewGroup) this.cityList, false);
            ((TextView) viewInflate.findViewById(R.id.tvName)).setText(city.name);
            String strSubtitle = city.subtitle();
            TextView textView = (TextView) viewInflate.findViewById(R.id.tvSub);
            if (strSubtitle.isEmpty()) {
                textView.setVisibility(8);
            } else {
                textView.setText(strSubtitle);
            }
            viewInflate.findViewById(R.id.ivPin).setVisibility(city.located ? 0 : 8);
            // 索引在拖动交换后会变，点击时按视图在列表中的实际位置取，不用渲染时捕获的值
            viewInflate.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.select(CityActivity.this.cityList.indexOfChild(view));
                }
            });
            viewInflate.findViewById(R.id.btnDelete).setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.5
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.removeCity(CityActivity.this.cityList.indexOfChild(((View) view.getParent())));
                }
            });
            viewInflate.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.lumina.weather.CityActivity.7
                @Override // android.view.View.OnLongClickListener
                public boolean onLongClick(View view) {
                    CityActivity.this.startDrag(view);
                    return true;
                }
            });
            viewInflate.setOnTouchListener(this.rowTouch);
            this.cityList.addView(viewInflate);
        }
    }

    /**
     * 长按进入拖动。定位城市在首位时固定不动，其余行可拖动，松手保存。
     */
    private void startDrag(View view) {
        if (this.dragging || this.removing || this.dropping) {
            return;
        }
        int indexOfChild = this.cityList.indexOfChild(view);
        if (indexOfChild < 0) {
            return;
        }
        if (indexOfChild == 0 && this.cities.get(0).located) {
            toast("定位城市固定在首位");
            return;
        }
        this.dragging = true;
        this.dragView = view;
        this.dragIndex = indexOfChild;
        this.dragTarget = indexOfChild;
        this.dragDownRawY = this.rowDownY;
        this.lastRawY = this.rowDownY;
        this.dragScroll0 = this.cityScroll == null ? 0 : this.cityScroll.getScrollY();
        this.edgeDir = 0;
        this.edgeDepth = 0;
        this.edgeTicks = 0;
        // 列表还在惯性滑动时按下：先把 fling 掐掉，否则起手几帧行会被带着跑，跟手是"黏"的
        if (this.cityScroll != null) {
            this.cityScroll.smoothScrollBy(0, 0);
        }
        // 长按成功的触感反馈：手指贴在屏幕上时，视觉变化要慢半拍，震动先给"拿起来了"的确认
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        // 抬高 Z 轴：LinearLayout 里后添加的兄弟会盖住先添加的，往下拖时行会被下方行压在
        // 底下。抬 Z 后它由 ViewGroup 排到最上层绘制，拖动中是唯一浮起的元素（排他性）。
        // 不用 bringToFront——那会打乱子视图顺序，而子视图顺序必须与 cities 一一对应
        view.setTranslationZ(16.0f);
        // 关掉裁剪链：被拖行浮到搜索框/定位行/标题之上，不被容器边界切掉（排他性）
        this.setDragClip(false);
        // 行步距 = 列表标准格距（前两行顶部差，含外边距）。让位时所有行按同一个格距挪，
        // 各行高度一致才不会错位；原先按"被拖行与相邻行"的差取值，末行会退化成行高、少掉间距
        if (this.cityList.getChildCount() >= 2) {
            this.rowStep = this.cityList.getChildAt(1).getTop() - this.cityList.getChildAt(0).getTop();
        } else {
            this.rowStep = view.getHeight();
        }
        if (this.rowStep <= 0) {
            this.rowStep = view.getHeight() > 0 ? view.getHeight() : 1;
        }
        // 拖动开始时先清掉上一轮可能残留的平移动画；让位位移由 applyShift 按 dy 逐帧覆盖
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row == null) {
                continue;
            }
            row.animate().cancel();
            if (row != view) {
                row.setTranslationY(0.0f);
            }
        }
        int[] iArr = new int[2];
        view.getLocationOnScreen(iArr);
        this.dragGrabOffset = (iArr[1] + (view.getHeight() / 2)) - this.rowDownY;
        // 拿起来要"抬"得有重量感：90ms 太短会像被弹起，150ms + 缓起缓收的曲线更像手把物品拎起来，
        // 而不是开关一拨就弹开。松手比拿起略长、尾段更缓，呼应"落定"。
        view.animate().scaleX(1.03f).scaleY(1.03f).alpha(0.96f)
                .setDuration(150L).setInterpolator(new PathInterpolator(0.25f, 0.1f, 0.25f, 1.0f)).start();
        // 拖动期间不让 ScrollView 抢走后续事件
        view.getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void onDragMove(float rawY) {
        this.lastRawY = rawY;
        updateDrag(rawY);
        updateEdge(rawY);
    }

    /** 跟手位移 + 落位目标判定 + 其余行让位 */
    private void updateDrag(float rawY) {
        if (this.dragView == null || this.cityList.indexOfChild(this.dragView) < 0) {
            // 列表被重建过（定位回调、搜索等），拖动目标已不在树上，立即收手
            endDrag();
            return;
        }
        int scrollY = this.cityScroll == null ? 0 : this.cityScroll.getScrollY();
        // 绝对量计算：手指位移 + 期间内容滚动的补偿。逐帧累加会漂，滚出去再滚回来就错位
        float f = (rawY - this.dragDownRawY) + (scrollY - this.dragScroll0);
        int first = this.cities.get(0).located ? 1 : 0;
        View firstRow = this.cityList.getChildAt(first);
        View lastRow = this.cityList.getChildAt(this.cityList.getChildCount() - 1);
        if (firstRow != null && lastRow != null) {
            float minTy = firstRow.getTop() - this.dragView.getTop();
            float maxTy = (lastRow.getTop() + lastRow.getHeight() - this.dragView.getHeight()) - this.dragView.getTop();
            f = Math.max(minTy, Math.min(maxTy, f));
        }
        this.dragView.setTranslationY(f);
        // 让位先按 dy 连续落位（纯函数），下面判定目标再读这些实际位移。位移与 dy 一一
        // 对应、随手指单调变化，不会脱节，也不会「越拖越滞」死锁。
        applyShift(f);
        // 手指直接映射目标行：手指（加固定抓握偏移）落到哪行的区间内就指向哪行。
        this.cityList.getLocationOnScreen(this.tmpLoc);
        int dragCenter = (((int) (rawY + this.dragGrabOffset)) - this.tmpLoc[1]);
        // 滞回带：手指停在两行中线上时不要来回换目标。原先只比行 top、且没有回差，
        // 指尖微抖就会让 dragTarget 在两行之间反复横跳，让位动画跟着反复反向，看着一卡一卡
        int hyst = Math.max(6, Math.min(18, this.rowStep / 5));
        int i = this.dragIndex;
        for (int i2 = first; i2 < this.cityList.getChildCount(); i2++) {
            if (i2 == this.dragIndex) {
                continue;
            }
            View childAt = this.cityList.getChildAt(i2);
            if (childAt == null) {
                continue;
            }
            // 行中心读刚写下的实际让位位移（不是旧的满格目标）。让位量随 dy 连续爬升，
            // 翻转点自然落在两行中线 ±hyst 处；此前按「满格目标」算，翻转被推迟到被拖行
            // 中心越过让位行中心之后，那一刻进度已封顶，行从 0 瞬移到满格——突然互换的根源
            int center = childAt.getTop() + (int) childAt.getTranslationY() + (childAt.getHeight() / 2);
            if (this.dragIndex < i2) {
                // 已纳入目标的行：手指要退回中线以下才踢出；未纳入：越过中线才算进来
                int need = center + (i2 <= this.dragTarget ? -hyst : hyst);
                if (dragCenter > need) {
                    i = Math.max(i, i2);
                }
            } else {
                int need = center + (i2 >= this.dragTarget ? hyst : -hyst);
                if (dragCenter < need) {
                    i = Math.min(i, i2);
                }
            }
        }
        this.dragTarget = i;
    }

    /**
     * 手指贴近上下边缘时继续滚动列表。深度决定速度（每帧 3~14px，约 180~840px/s），
     * 由动画帧回调逐帧推进；原先 60ms 一次 scrollBy(24) 是跳步，边缘滚动看着一顿一顿。
     */
    private void updateEdge(float rawY) {
        if (this.cityScroll == null || this.dragView == null) {
            return;
        }
        this.cityScroll.getLocationOnScreen(this.tmpLoc);
        int edge = 140;
        int topEdge = this.tmpLoc[1] + edge;
        int bottomEdge = (this.tmpLoc[1] + this.cityScroll.getHeight()) - edge;
        if (rawY < topEdge) {
            this.edgeDir = -1;
            this.edgeDepth = (int) (topEdge - rawY);
        } else if (rawY > bottomEdge) {
            this.edgeDir = 1;
            this.edgeDepth = (int) (rawY - bottomEdge);
        } else {
            this.edgeDir = 0;
            this.edgeTicks = 0;
        }
        if (this.edgeDir != 0 && !this.edgeRunning) {
            this.edgeRunning = true;
            // 挂在滚动容器上按帧回调：跟 Choreographer 同拍，滚动才是连续的
            this.cityScroll.postOnAnimation(this.edgeScrollTick);
        }
    }

    private final Runnable edgeScrollTick = new Runnable() {
        @Override // java.lang.Runnable
        public void run() {
            if (!CityActivity.this.dragging || CityActivity.this.edgeDir == 0 || CityActivity.this.cityScroll == null) {
                CityActivity.this.edgeRunning = false;
                return;
            }
            int step = Math.max(2, Math.min(20, CityActivity.this.edgeDepth / 6)) + Math.min(10, CityActivity.this.edgeTicks / 6);
            CityActivity.this.edgeTicks++;
            int before = CityActivity.this.cityScroll.getScrollY();
            CityActivity.this.cityScroll.scrollBy(0, CityActivity.this.edgeDir * step);
            if (CityActivity.this.cityScroll.getScrollY() == before) {
                // 已经滚到顶/底，再滚也没有变化：停下，避免空转占着帧回调
                CityActivity.this.edgeDir = 0;
                CityActivity.this.edgeRunning = false;
                return;
            }
            // 滚动后行要高跟手，重新按当前滚动位置算一次位移与目标
            CityActivity.this.updateDrag(CityActivity.this.lastRawY);
            CityActivity.this.cityScroll.postOnAnimation(this);
        }
    };

    /**
     * 其余行实时让位：按被拖行的实际位移 {@code dy} 连续驱动，是 dy 的纯函数。
     *
     * 前两版的问题：位移公式本该从 0 起算、随手指连续爬升，却被「目标区间」这条二元闸门
     * 拦着——而目标翻转发生在手指越过两行中线之后。翻转那一刻 dy 已走过一整格，进度直接
     * 封顶到 1，让位行从 0 格瞬移到满格，观感就是「突然互换」。闸门还让公式在正向拖动时
     * 从未真正生效过，所谓跟随只出现在手指回退时。
     *
     * 现在让位与目标解耦：往下拖时（dy&gt;0），被拖行下方的行依次上移让位——第 order 格在
     * 被拖行越过它前一格后起步，越过它本身时恰好满格；往上拖（dy&lt;0）对称。两行相向而过、
     * 中线相遇、满格分离，与被拖行跟手的节奏完全同拍；手指停让位也停，往回带就跟着退。
     *
     * @param dy 被拖行的实际位移（已含滚动补偿、已按首末行边界 clamp）
     */
    private void applyShift(float dy) {
        int from = this.dragIndex;
        float step = Math.max(1.0f, this.rowStep);
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row == null || row == this.dragView) {
                continue;
            }
            float ty;
            if (k > from) {
                // 下方行：被拖行下移时它上移让位。shiftProgress 对 dy<0 返回 0，天然不回退成负
                ty = -step * ShiftMath.shiftProgress(dy, k - from, step);
            } else {
                // 上方行：被拖行上移（dy<0）时它下移让位，用 -dy 折算成与下方行同款公式
                ty = step * ShiftMath.shiftProgress(-dy, from - k, step);
            }
            row.animate().cancel();
            row.setTranslationY(ty);
        }
    }

    /** 拖动中被外部重建列表（定位回调等）时静默收手，避免继续操作已失效的行 */
    /** 拖动时关掉裁剪链，被拖行才能浮到搜索框/定位行/标题之上（排他性）；收手即恢复 */
    private void setDragClip(boolean z) {
        if (this.cityScroll != null) {
            this.cityScroll.setClipChildren(z);
        }
        if (this.cityScroll != null && this.cityScroll.getChildCount() > 0) {
            View inner = this.cityScroll.getChildAt(0);
            if (inner instanceof ViewGroup) {
                ((ViewGroup) inner).setClipChildren(z);
            }
        }
        if (this.cityList != null) {
            this.cityList.setClipChildren(z);
        }
    }

    private void cancelDragQuiet() {
        stopEdgeScroll();
        if (this.dragView != null) {
            if (this.dragView.getParent() != null) {
                this.dragView.getParent().requestDisallowInterceptTouchEvent(false);
            }
            this.dragView.animate().cancel();
            this.dragView.setTranslationY(0.0f);
            this.dragView.setScaleX(1.0f);
            this.dragView.setScaleY(1.0f);
            this.dragView.setAlpha(1.0f);
        }
        this.dragging = false;
        this.dropping = false;
        this.dragView = null;
        this.dragIndex = -1;
        this.dragTarget = -1;
        // 收手恢复裁剪，被拖行回到列表内正常显示
        this.setDragClip(true);
    }

    /**
     * 松手：被拖行滑到目标格位，其余行保持已让出的位置，动画结束再提交数据重排。
     * 原先松手瞬间把所有平移清零再整表重建，画面会先弹回原位再跳到新位，两次跳动；
     * 现在让位位移与最终布局完全一致，重建那一刻画面不动。
     */
    private void endDrag() {
        if (this.dropping) {
            return;
        }
        View viewOld = this.dragView;
        if (viewOld == null) {
            cancelDragQuiet();
            return;
        }
        if (viewOld.getParent() == null) {
            // 行已不在树上（列表被重建过）：按旧索引重排只会错位，静默收手即可
            cancelDragQuiet();
            return;
        }
        stopEdgeScroll();
        if (viewOld.getParent() != null) {
            viewOld.getParent().requestDisallowInterceptTouchEvent(false);
        }
        int from = this.dragIndex;
        int to = this.dragTarget;
        boolean moved = to >= 0 && from >= 0 && to != from && from < this.cities.size();
        final float finalTy = moved ? (to - from) * this.rowStep : 0.0f;
        final boolean zMoved = moved;
        // 落位时长按「剩余距离」算：松得离目标越近滑得越快。原先传 total 距离，松得越近反而
        // 给越长时长，最后几步像在爬。一格 150ms 起、跨多格才拉长、封顶 280ms，曲线用平滑
        // 减速，从手指松开的速度里"顺势滑过去"。
        float draggedFrom = viewOld.getTranslationY();
        float draggedRemain = Math.abs(finalTy - draggedFrom);
        long dropMs = ShiftMath.dropDuration(finalTy - draggedFrom, this.rowStep);
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row == null || row == viewOld) {
                continue;
            }
            float want = 0.0f;
            if (moved) {
                if (to > from && k > from && k <= to) {
                    want = -this.rowStep;
                } else if (to < from && k >= to && k < from) {
                    want = this.rowStep;
                }
            }
            row.animate().cancel();
            if (row.getTranslationY() != want) {
                // 让位行与被拖行同速滑停：剩余越多时长越长、越少越短。若全行共用同一段时长，
                // 剩得多的行就得走更快，刚过中线就松手时被挤走的行会"窜"一下
                long rowMs = ShiftMath.settleDuration(Math.abs(want - row.getTranslationY()),
                        draggedRemain, dropMs);
                row.animate().translationY(want).setDuration(rowMs)
                        .setInterpolator(new PathInterpolator(0.15f, 0.6f, 0.2f, 1.0f)).start();
            }
        }
        this.dragging = false;
        this.dropping = true;
        // 被拖行滑到目标格位并恢复原尺寸，动画收尾时才真正重排数据
        viewOld.animate().translationY(finalTy).scaleX(1.0f).scaleY(1.0f).alpha(1.0f)
                .setDuration(dropMs).setInterpolator(new PathInterpolator(0.15f, 0.6f, 0.2f, 1.0f))
                .withEndAction(new Runnable() { // from class: com.lumina.weather.CityActivity.13
                    @Override // java.lang.Runnable
                    public void run() {
                        commitDrop(zMoved, from, to);
                    }
                }).start();
    }

    private void stopEdgeScroll() {
        this.edgeDir = 0;
        this.edgeRunning = false;
        if (this.cityScroll != null) {
            this.cityScroll.removeCallbacks(this.edgeScrollTick);
        }
        this.ui.removeCallbacks(this.edgeScrollTick);
    }

    /** 落位动画结束后提交：重排数据并重建（重建出的位置与动画终态一致，不跳帧） */
    private void commitDrop(boolean moved, int from, int to) {
        View dragged = this.dragView;
        if (isFinishing() || isDestroyed() || dragged == null) {
            return;
        }
        this.dropping = false;
        this.dragView = null;
        this.dragIndex = -1;
        this.dragTarget = -1;
        if (moved) {
            int size = this.cities.size();
            Models.City cityRemove = this.cities.remove(Math.max(0, Math.min(from, size - 1)));
            this.cities.add(Math.max(0, Math.min(to, this.cities.size())), cityRemove);
        } else {
            dragged.setTranslationY(0.0f);
            dragged.setScaleX(1.0f);
            dragged.setScaleY(1.0f);
            dragged.setAlpha(1.0f);
        }
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row != null) {
                row.animate().cancel();
                row.setTranslationY(0.0f);
            }
        }
        this.setDragClip(true);
        if (moved) {
            renderCities();
        }
        Prefs.get(this).saveCities(this.cities);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void select(int i) {
        Prefs prefs = Prefs.get(this);
        prefs.setCurrentIndex(i);
        prefs.setCurrentKey(this.cities.get(i).key());
        prefs.saveCities(this.cities);
        setResult(-1);
        finish();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void removeCity(int i) {
        if (this.removing || this.dragging) {
            return;
        }
        Models.City cityTarget = this.cities.get(i);
        this.removing = true;
        Prefs prefs = Prefs.get(this);
        Models.City cityRemove = this.cities.remove(i);
        // 允许删光：空列表回到主页会显示定位引导，定位成功即重建第一城
        if (this.cities.isEmpty()) {
            prefs.setCurrentIndex(0);
            prefs.setCurrentKey("");
            prefs.saveCities(this.cities);
            this.removing = false;
            setResult(-1);
            finish();
            return;
        }
        int currentIndex = prefs.getCurrentIndex();
        // 先按删除位置平移，再按新长度兜底。
        // 反过来的话，删掉前面的城市时旧索引可能已越过新长度，被误判成"删的是末尾"而重置到首个城市。
        if (i < currentIndex) {
            currentIndex--;
        }
        if (currentIndex < 0 || currentIndex >= this.cities.size()) {
            currentIndex = 0;
        }
        prefs.setCurrentIndex(currentIndex);
        if (prefs.getCurrentKey().equals(cityRemove.key())) {
            prefs.setCurrentKey(this.cities.get(currentIndex).key());
        }
        prefs.saveCities(this.cities);
        // 先让这一行收起来，其余行顺势上移，动画结束后再重建（那时已无可见差异）
        collapseRow(this.cityList.getChildAt(i), new Runnable() { // from class: com.lumina.weather.CityActivity.10
            @Override // java.lang.Runnable
            public void run() {
                CityActivity.this.removing = false;
                if (CityActivity.this.isFinishing() || CityActivity.this.isDestroyed()) {
                    return;
                }
                CityActivity.this.renderCities();
            }
        });
    }

    private void collapseRow(final View view, final Runnable runnable) {
        if (view == null || view.getHeight() <= 0) {
            runnable.run();
            return;
        }
        final int height = view.getHeight();
        ValueAnimator valueAnimator = ValueAnimator.ofInt(height, 0);
        valueAnimator.setDuration(180L);
        valueAnimator.setInterpolator(new DecelerateInterpolator());
        valueAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.CityActivity.11
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator2) {
                int iIntValue = ((Integer) valueAnimator2.getAnimatedValue()).intValue();
                ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
                layoutParams.height = iIntValue;
                view.setLayoutParams(layoutParams);
                view.setAlpha(height == 0 ? 0.0f : ((float) iIntValue) / height);
            }
        });
        valueAnimator.addListener(new AnimatorListenerAdapter() { // from class: com.lumina.weather.CityActivity.12
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                runnable.run();
            }
        });
        valueAnimator.start();
    }

    /* 取消待执行的网络搜索防抖任务（本地命中或输入清空时用） */
    private void cancelPendingSearch() {
        if (this.pendingSearch != null) {
            this.debounce.removeCallbacks(this.pendingSearch);
            this.pendingSearch = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void doSearch(final String str) {
        // 本地库已在 afterTextChanged 即时检索过（微秒级），走到这里说明本地未命中，
        // 直接异步走网络兜底（区县/乡镇/国外地名）
        new Thread(new Runnable() { // from class: com.lumina.weather.CityActivity.6
            @Override // java.lang.Runnable
            public void run() {
                try {
                    final ArrayList<Models.City> arrayListSearchCity = WeatherApi.searchCity(str);
                    CityActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.CityActivity.6.1
                        @Override // java.lang.Runnable
                        public void run() {
                            CityActivity.this.showSearch(arrayListSearchCity);
                        }
                    });
                } catch (Exception e) {
                    CityActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.CityActivity.6.2
                        @Override // java.lang.Runnable
                        public void run() {
                            CityActivity.this.toast("搜索失败，请检查网络");
                        }
                    });
                }
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showSearch(ArrayList<Models.City> arrayList) {
        this.searchList.removeAllViews();
        if (arrayList == null) {
            this.tvSearchHeader.setVisibility(8);
            return;
        }
        boolean z = this.tvSearchHeader.getVisibility() != 0;
        this.tvSearchHeader.setVisibility(0);
        if (z) {
            // 标题只在从无到有时淡入，连续搜索不重播
            this.tvSearchHeader.setAlpha(0.0f);
            this.tvSearchHeader.animate().alpha(1.0f).setDuration(160L).start();
        }
        if (arrayList.isEmpty()) {
            this.tvSearchHeader.setText("未找到结果，换个名称试试");
            return;
        }
        this.tvSearchHeader.setText("搜索结果");
        LayoutInflater layoutInflaterFrom = LayoutInflater.from(this);
        for (final Models.City city : arrayList) {
            View viewInflate = layoutInflaterFrom.inflate(R.layout.item_city, (ViewGroup) this.searchList, false);
            ((TextView) viewInflate.findViewById(R.id.tvName)).setText(city.name);
            String strSubtitle = city.subtitle();
            TextView textView = (TextView) viewInflate.findViewById(R.id.tvSub);
            if (strSubtitle.isEmpty()) {
                textView.setVisibility(8);
            } else {
                textView.setText(strSubtitle);
            }
            ImageView imageView = (ImageView) viewInflate.findViewById(R.id.btnDelete);
            imageView.setImageResource(R.drawable.ic_add);
            viewInflate.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.7
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.addCity(city, viewInflate);
                }
            });
            imageView.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.8
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.addCity(city, viewInflate);
                }
            });
            this.searchList.addView(viewInflate);
        }
        // 前 8 条依次淡入，长列表也不至于拖沓
        int childCount = this.searchList.getChildCount();
        for (int i = 0; i < childCount && i < 8; i++) {
            View childAt = this.searchList.getChildAt(i);
            childAt.setAlpha(0.0f);
            childAt.animate().alpha(1.0f).setStartDelay(i * 24L).setDuration(180L).start();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void addCity(Models.City city, View rowView) {
        // 名额 1+9：定位城特殊置顶、独占一个槽位，手动城市最多 9 个
        if (Prefs.manualQuotaUsed(this.cities) >= Prefs.MAX_CITIES - 1) {
            toast("手动城市最多 " + (Prefs.MAX_CITIES - 1) + " 个，定位城市不占名额");
            return;
        }
        Iterator<Models.City> it = this.cities.iterator();
        while (it.hasNext()) {
            if (it.next().key().equals(city.key())) {
                toast("城市已存在");
                return;
            }
        }
        this.cities.add(city);
        Prefs prefs = Prefs.get(this);
        prefs.saveCities(this.cities);
        // 留在添加页：不切当前城、不结束本页；setResult 让主页在返回时统一重载
        setResult(-1);
        toast("已添加 " + city.name);
        renderCities();
        if (rowView != null) {
            rowView.animate().alpha(0.0f).setDuration(140L).withEndAction(new Runnable() { // from class: com.lumina.weather.CityActivity.10
                @Override // java.lang.Runnable
                public void run() {
                    CityActivity.this.searchList.removeView(rowView);
                }
            }).start();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void locate() {
        // 与主页定位同一套：流程进行中（含权限弹窗挂着）重复触发直接忽略，
        // 否则进度计数配对不上，定位行会卡在「定位中…」收不了尾
        if (this.locateBusy) {
            return;
        }
        if (this.locator == null) {
            this.locator = new Locator(this, new Locator.Callback() { // from class: com.lumina.weather.CityActivity.9
                @Override // com.lumina.weather.util.Locator.Callback
                public void onProgress(String str) {
                    // 主线文案始终是「定位中…」（有精度就附上），与主页一致；
                    // 「解析地名…」这类子步骤直接盖上去会让文字反复跳，看起来像闪
                    CityActivity.this.tvLocate.setText(Tips.isLocating(str) ? str : Tips.LOCATING);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onLocated(Models.City city) {
                    if (CityActivity.this.isFinishing() || CityActivity.this.isDestroyed()) {
                        return;
                    }
                    CityActivity.this.locateBusy = false;
                    CityActivity.this.tvLocate.setText("定位到我的位置");
                    CityActivity.this.saveLocated(city);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onError(String str) {
                    CityActivity.this.locateBusy = false;
                    // 定位失败把行内文案还原回原样，否则定位行一直挂着「定位中…」
                    CityActivity.this.tvLocate.setText("定位到我的位置");
                    CityActivity.this.toast(str);
                }
            });
        }
        // 点下定位先给反馈：定位行直接写「定位中…」（页面内常驻，与主页一致），
        // 再补一句同文案的提示条。文案集中在 Tips，两页共用一份，不会各写各的
        this.locateBusy = true;
        this.tvLocate.setText(Tips.LOCATING);
        this.toastProcess(Tips.LOCATING);
        this.locator.start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveLocated(Models.City city) {
        int i = -1;
        for (int i2 = 0; i2 < this.cities.size(); i2++) {
            if (this.cities.get(i2).located) {
                i = i2;
                break;
            }
        }
        if (i >= 0) {
            // 已有定位城市：替换并挪回首 位，定位城市固定第一、不参与拖动
            Models.City cityOld = this.cities.get(i);
            this.cities.remove(i);
            this.cities.add(0, city);
            // 与主页一致：定位城坐标微调会让 key 变化，旧缓存已失效要清掉，
            // 否则回到主页仍显示上一处定位的天气
            if (!cityOld.key().equals(city.key())) {
                Prefs.get(this).clearWeatherCache(cityOld.key());
            }
        } else {
            // 定位城独占槽位不占手动名额。老版本数据可能已有 10 个手动城（当时上限按总数算），
            // 定位城必须先挤掉一个再进，否则总数 11 会在下次读取时被截断，静默丢掉末尾城市
            while (this.cities.size() >= Prefs.MAX_CITIES) {
                int i3 = -1;
                for (int i4 = this.cities.size() - 1; i4 >= 0; i4--) {
                    if (!this.cities.get(i4).located) {
                        i3 = i4;
                        break;
                    }
                }
                if (i3 < 0) {
                    break;
                }
                this.cities.remove(i3);
            }
            this.cities.add(0, city);
        }
        Prefs prefs = Prefs.get(this);
        prefs.saveCities(this.cities);
        prefs.setCurrentIndex(0);
        prefs.setCurrentKey(city.key());
        toast(Tips.LOCATED + (city.detail.isEmpty() ? city.name : city.name + city.detail));
        setResult(-1);
        finish();
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        if (this.locator == null || !this.locator.onRequestPermissionsResult(i, iArr)) {
            super.onRequestPermissionsResult(i, strArr, iArr);
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        stopEdgeScroll();
        if (this.locator != null) {
            this.locator.stop();
        }
        this.ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(String str) {
        showToast(str, false);
    }

    /** 过程性提示（「定位中…」）：临时状态，可被下一条顶掉，否则成功提示要排在它后面等 2 秒 */
    private void toastProcess(String str) {
        showToast(str, true);
    }

    /** 与主页同一套规则：只有过程性提示允许被取消，错误与结果提示宁可排队也不丢 */
    private void showToast(String str, boolean process) {
        if (this.lastToast != null && this.lastToastIsProcess) {
            this.lastToast.cancel();
        }
        this.lastToast = Toast.makeText(this, str, Toast.LENGTH_SHORT);
        this.lastToastIsProcess = process;
        this.lastToast.show();
    }
}
