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
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.util.Locator;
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
    /* 收起动画的 180ms 里数据已变、界面未变，期间不再接受删除，避免按旧索引误删 */
    private boolean removing = false;
    /* 长按拖动排序：定位城固定在首位，其余行可拖动，松手保存 */
    private boolean dragging = false;
    private View dragView;
    private int dragIndex = -1;
    /* 松手时落位目标（手指所指向的行），拖动全程只记不改，松手才真正重排 */
    private int dragTarget = -1;
    private float dragStartY;
    private float rowDownY;
    /* 按下时手指到行中心的距离。拖动中「手指位置 + 此偏移」即行中心，判定不再逐格滞后 */
    private float dragGrabOffset;
    /* 相邻两行的间距（行高 + 外边距）。让位时其他行按它整体平移一格 */
    private int rowStep;
    /* 边缘自动滚动的上次触发时刻，用于节流 */
    private long lastEdgeScrollMs;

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
                if (CityActivity.this.pendingSearch != null) {
                    CityActivity.this.debounce.removeCallbacks(CityActivity.this.pendingSearch);
                }
                final String strTrim = editable.toString().trim();
                if (strTrim.isEmpty()) {
                    CityActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.CityActivity.3.1
                        @Override // java.lang.Runnable
                        public void run() {
                            CityActivity.this.showSearch(null);
                        }
                    });
                    return;
                }
                CityActivity.this.pendingSearch = new Runnable() { // from class: com.lumina.weather.CityActivity.3.2
                    @Override // java.lang.Runnable
                    public void run() {
                        CityActivity.this.doSearch(strTrim);
                    }
                };
                CityActivity.this.debounce.postDelayed(CityActivity.this.pendingSearch, 400L);
            }
        });
        if (this.cityScroll != null) {
            this.cityScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() { // from class: com.lumina.weather.CityActivity.8
                @Override // android.view.View.OnScrollChangeListener
                public void onScrollChange(View view, int i, int i2, int i3, int i4) {
                    // 拖动中内容滚了多少，跟手基准就补回多少，行保持在手指下方
                    if (CityActivity.this.dragging) {
                        CityActivity.this.dragStartY -= i4;
                    }
                }
            });
        }
        renderCities();
    }

    private void renderCities() {
        if (this.dragging) {
            // 拖动中被外部重建（如定位回调）：先静默收手，别让后续操作落在已失效的行上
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
        if (this.dragging || this.removing) {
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
        this.dragStartY = this.rowDownY;
        this.lastEdgeScrollMs = 0L;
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
        int[] iArr = new int[2];
        view.getLocationOnScreen(iArr);
        this.dragGrabOffset = (iArr[1] + (view.getHeight() / 2)) - this.rowDownY;
        view.animate().scaleX(1.03f).scaleY(1.03f).alpha(0.9f).setDuration(120L).setInterpolator(new DecelerateInterpolator()).start();
        // 拖动期间不让 ScrollView 抢走后续事件
        view.getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void onDragMove(float rawY) {
        if (this.dragView == null || this.cityList.indexOfChild(this.dragView) < 0) {
            // 列表被重建过（定位回调、搜索等），拖动目标已不在树上，立即收手
            endDrag();
            return;
        }
        // 跟手位移，并钳制在可到达范围内：定位城固定首位时不能拖到它上面去
        int first = this.cities.get(0).located ? 1 : 0;
        float f = rawY - this.dragStartY;
        View firstRow = this.cityList.getChildAt(first);
        View lastRow = this.cityList.getChildAt(this.cityList.getChildCount() - 1);
        if (firstRow != null && lastRow != null) {
            float minTy = firstRow.getTop() - this.dragView.getTop();
            float maxTy = (lastRow.getTop() + lastRow.getHeight() - this.dragView.getHeight()) - this.dragView.getTop();
            f = Math.max(minTy, Math.min(maxTy, f));
        }
        this.dragView.setTranslationY(f);
        // 手指直接映射目标行：手指（加固定抓握偏移）落到哪行的区间内就指向哪行。
        // 判定用「让位后」的位置（getTop + 当前让位偏移），避免与视觉脱节
        int[] iArr = new int[2];
        this.cityList.getLocationOnScreen(iArr);
        int dragCenter = (((int) (rawY + this.dragGrabOffset)) - iArr[1]);
        int i = this.dragIndex;
        for (int i2 = first; i2 < this.cityList.getChildCount(); i2++) {
            if (i2 == this.dragIndex) {
                continue;
            }
            View childAt = this.cityList.getChildAt(i2);
            if (childAt == null) {
                continue;
            }
            int top = childAt.getTop() + ((int) childAt.getTranslationY());
            if (this.dragIndex < i2 && dragCenter > top) {
                i = Math.max(i, i2);
            } else if (this.dragIndex > i2 && dragCenter < top + childAt.getHeight()) {
                i = Math.min(i, i2);
            }
        }
        this.dragTarget = i;
        // 其余行实时让位：被拖行让开的位置由它们平移补上（纯 translation，不重建）
        applyShift(this.dragIndex, i);
        // 手指贴近上下边缘时列表自动滚动，滚动量由监听器补回基准，行保持贴手。
        // 按进入边缘的深度定速度并做 60ms 节流：原先每个 move 事件都 smoothScrollBy，
        // 手指停在边缘会被连续叠加，一路滚到底停不下来
        ScrollView scrollView = this.cityScroll;
        if (scrollView != null) {
            scrollView.getLocationOnScreen(iArr);
            int edge = 140;
            int topEdge = iArr[1] + edge;
            int bottomEdge = (iArr[1] + scrollView.getHeight()) - edge;
            int dy = 0;
            if (rawY < topEdge) {
                dy = -(((int) (topEdge - rawY)) / 6) - 4;
            } else if (rawY > bottomEdge) {
                dy = (((int) (rawY - bottomEdge)) / 6) + 4;
            }
            long now = System.currentTimeMillis();
            if (dy != 0 && now - this.lastEdgeScrollMs >= 60) {
                this.lastEdgeScrollMs = now;
                scrollView.scrollBy(0, Math.max(-24, Math.min(24, dy)));
            }
        }
    }

    /** 其余行实时让位：被拖行从 from 挪到 to，中间的行整体平移一格让出空位 */
    private void applyShift(int from, int to) {
        int lo = Math.min(from, to);
        int hi = Math.max(from, to);
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row == null || row == this.dragView) {
                continue;
            }
            float ty = 0.0f;
            if (to > from && k > from && k <= hi) {
                ty = -this.rowStep;          // 往下拖：中间行上移让位
            } else if (to < from && k >= lo && k < from) {
                ty = this.rowStep;           // 往上拖：中间行下移让位
            }
            if (row.getTranslationY() != ty) {
                row.animate().translationY(ty).setDuration(120L).setInterpolator(new DecelerateInterpolator()).start();
            }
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
        if (this.dragView != null) {
            if (this.dragView.getParent() != null) {
                this.dragView.getParent().requestDisallowInterceptTouchEvent(false);
            }
            this.dragView.setTranslationY(0.0f);
            this.dragView.setScaleX(1.0f);
            this.dragView.setScaleY(1.0f);
            this.dragView.setAlpha(1.0f);
        }
        this.dragging = false;
        this.dragView = null;
        this.dragIndex = -1;
        this.dragTarget = -1;
        // 收手恢复裁剪，被拖行回到列表内正常显示
        this.setDragClip(true);
    }

    private void endDrag() {
        View viewOld = this.dragView;
        if (viewOld != null && viewOld.getParent() != null) {
            viewOld.getParent().requestDisallowInterceptTouchEvent(false);
        }
        // 先撤销所有让位平移，再决定落位，避免残留位移跟着重绘一起错位
        for (int k = 0; k < this.cityList.getChildCount(); k++) {
            View row = this.cityList.getChildAt(k);
            if (row != null && row != viewOld) {
                row.setTranslationY(0.0f);
            }
        }
        if (viewOld != null) {
            viewOld.setTranslationY(0.0f);
        }
        boolean moved = this.dragTarget >= 0 && this.dragIndex >= 0
                && this.dragTarget != this.dragIndex
                && this.dragIndex < this.cities.size();
        // 先把索引存进局部变量再清状态：此前直接在清完状态后用 this.dragTarget（已是 -1）
        // 去 cities.add(-1)，每次真正换位必崩 IndexOutOfBoundsException
        int from = this.dragIndex;
        int to = this.dragTarget;
        // 先清状态再重绘，防止 renderCities 里的收手逻辑再次进入 endDrag
        this.dragging = false;
        this.dragView = null;
        this.dragIndex = -1;
        this.dragTarget = -1;
        if (moved) {
            int size = this.cities.size();
            Models.City cityRemove = this.cities.remove(Math.max(0, Math.min(from, size - 1)));
            this.cities.add(Math.max(0, Math.min(to, this.cities.size())), cityRemove);
            renderCities();
        } else if (viewOld != null) {
            // 原地松手：还原拖动的缩放/透明度
            viewOld.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(120L).setInterpolator(new DecelerateInterpolator()).start();
        }
        if (this.cities != null) {
            Prefs.get(this).saveCities(this.cities);
        }
        // 收手恢复裁剪链，被拖行回到列表内正常显示
        this.setDragClip(true);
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

    /* JADX INFO: Access modifiers changed from: private */
    public void doSearch(final String str) {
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
                    // 进度常驻显示在定位行，与主页顶部「定位中…」一致，不闪退
                    CityActivity.this.tvLocate.setText(str);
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
        // 再补一句 toast。反查地名在网络不顺时要等几秒，只有静默太隐蔽
        this.locateBusy = true;
        this.tvLocate.setText("定位中…");
        this.toast("正在定位…");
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
        toast("已定位到 " + (city.detail.isEmpty() ? city.name : city.name + city.detail));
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
        if (this.locator != null) {
            this.locator.stop();
        }
        this.ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(String str) {
        Toast.makeText(this, str, 0).show();
    }
}
