package com.lumina.weather;

import android.app.Activity;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import java.util.ArrayList;
import java.util.Iterator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class CityActivity extends Activity {
    private static final int REQ_LOC = 2001;
    private static final long LOCATE_TIMEOUT_MS = 3000L;
    private static final long CACHE_MAX_AGE_MS = 300000L;
    private static final float CACHE_ACCURACY_M = 200.0f;
    private static final float ACCEPT_ACCURACY_M = 500.0f;
    private ArrayList<Models.City> cities;
    private LinearLayout cityList;
    private EditText etSearch;
    private LocationManager lm;
    private LocationListener locListener;
    private Runnable pendingSearch;
    private LinearLayout searchList;
    private TextView tvLocate;
    private TextView tvMyHeader;
    private TextView tvSearchHeader;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Handler debounce = new Handler(Looper.getMainLooper());
    private Location bestFix;
    private Runnable timeoutTask;
    private boolean locating = false;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        CrashGuard.install(this);
        getWindow().getDecorView().setSystemUiVisibility(1280);
        setContentView(R.layout.activity_city);
        this.etSearch = (EditText) findViewById(R.id.etSearch);
        this.searchList = (LinearLayout) findViewById(R.id.searchList);
        this.cityList = (LinearLayout) findViewById(R.id.cityList);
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
        renderCities();
    }

    private void renderCities() {
        this.cityList.removeAllViews();
        this.tvMyHeader.setText("我的城市 · " + this.cities.size() + "/" + Prefs.MAX_CITIES);
        LayoutInflater layoutInflaterFrom = LayoutInflater.from(this);
        for (int i = 0; i < this.cities.size(); i++) {
            final int idx = i;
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
            viewInflate.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.select(idx);
                }
            });
            viewInflate.findViewById(R.id.btnDelete).setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.5
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.removeCity(idx);
                }
            });
            this.cityList.addView(viewInflate);
        }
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
        Models.City cityTarget = this.cities.get(i);
        if (Prefs.isDefaultCity(cityTarget)) {
            toast("北京为常驻城市，不可删除");
            return;
        }
        if (this.cities.size() > 1) {
            Prefs prefs = Prefs.get(this);
            Models.City cityRemove = this.cities.remove(i);
            int currentIndex = prefs.getCurrentIndex();
            if (currentIndex >= this.cities.size()) {
                currentIndex = 0;
            }
            if (i < currentIndex) {
                currentIndex--;
            }
            prefs.setCurrentIndex(currentIndex);
            if (prefs.getCurrentKey().equals(cityRemove.key())) {
                prefs.setCurrentKey(this.cities.get(currentIndex).key());
            }
            prefs.saveCities(this.cities);
            renderCities();
            return;
        }
        toast("至少保留一个城市");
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
        this.tvSearchHeader.setVisibility(0);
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
                    CityActivity.this.addCity(city);
                }
            });
            imageView.setOnClickListener(new View.OnClickListener() { // from class: com.lumina.weather.CityActivity.8
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    CityActivity.this.addCity(city);
                }
            });
            this.searchList.addView(viewInflate);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void addCity(Models.City city) {
        if (this.cities.size() >= Prefs.MAX_CITIES) {
            toast("最多保存 " + Prefs.MAX_CITIES + " 个城市，请先删除一个");
            return;
        }
        if (Prefs.isDefaultCity(city)) {
            toast("北京已是常驻城市");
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
        prefs.setCurrentIndex(this.cities.size() - 1);
        prefs.setCurrentKey(city.key());
        setResult(-1);
        finish();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void locate() {
        if (!this.locating) {
            if (checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != 0) {
                requestPermissions(new String[]{"android.permission.ACCESS_FINE_LOCATION"}, REQ_LOC);
            } else {
                doLocate();
            }
        }
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        if (i == REQ_LOC) {
            if (strArr.length <= 0 || iArr.length <= 0 || iArr[0] != 0) {
                toast("未授予定位权限");
            } else {
                doLocate();
            }
        }
    }

    private void doLocate() {
        if (this.locating) {
            return;
        }
        this.locating = true;
        this.bestFix = null;
        this.tvLocate.setText("定位中…");
        if (this.lm == null) {
            this.lm = (LocationManager) getSystemService("location");
        }
        // 多源融合：先取所有 provider 的最近定位（network/fused 优先），选精度最好的
        Location cached = bestLastKnown(CACHE_MAX_AGE_MS, 1000.0f);
        if (cached != null && cached.getAccuracy() > 0.0f && cached.getAccuracy() <= CACHE_ACCURACY_M) {
            reverseAndSave(cached);
            return;
        }
        this.bestFix = cached;
        // 同时监听全部可用 provider（GNSS 侧 GPS/北斗/GLONASS/Galileo 由系统统一输出）
        if (!requestFusion()) {
            if (this.bestFix != null) {
                reverseAndSave(this.bestFix);
                return;
            }
            this.locating = false;
            this.tvLocate.setText("定位到我的位置");
            toast("定位不可用，请检查系统定位开关");
            return;
        }
        this.timeoutTask = new Runnable() { // from class: com.lumina.weather.CityActivity.9
            @Override // java.lang.Runnable
            public void run() {
                CityActivity.this.finishLocate();
            }
        };
        this.ui.postDelayed(this.timeoutTask, LOCATE_TIMEOUT_MS);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finishLocate() {
        if (!this.locating) {
            return;
        }
        if (this.timeoutTask != null) {
            this.ui.removeCallbacks(this.timeoutTask);
            this.timeoutTask = null;
        }
        stopUpdates();
        if (this.bestFix != null) {
            reverseAndSave(this.bestFix);
            return;
        }
        this.locating = false;
        this.tvLocate.setText("定位到我的位置");
        toast("3 秒内未获取到定位，请到开阔处或开启 GPS 后重试");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public Location bestLastKnown(long j, float f) {
        if (this.lm == null) {
            this.lm = (LocationManager) getSystemService("location");
        }
        Location location = null;
        long jCurrentTimeMillis = System.currentTimeMillis();
        for (String str : new String[]{"network", "fused", "passive", "gps"}) {
            try {
                Location lastKnownLocation = this.lm.getLastKnownLocation(str);
                if (lastKnownLocation != null && jCurrentTimeMillis - lastKnownLocation.getTime() <= j && (f <= 0.0f || lastKnownLocation.getAccuracy() <= f) && (location == null || lastKnownLocation.getAccuracy() < location.getAccuracy())) {
                    location = lastKnownLocation;
                }
            } catch (Exception e) {
            }
        }
        return location;
    }

    private boolean requestFusion() {
        this.locListener = new LocationListener() { // from class: com.lumina.weather.CityActivity.10
            @Override // android.location.LocationListener
            public void onLocationChanged(Location location) {
                if (location == null) {
                    return;
                }
                float accuracy = location.getAccuracy();
                if (CityActivity.this.bestFix == null || accuracy < CityActivity.this.bestFix.getAccuracy()) {
                    CityActivity.this.bestFix = location;
                }
                if (accuracy > 0.0f) {
                    CityActivity.this.tvLocate.setText("定位中… 精度 " + Math.round(accuracy) + "m");
                }
                if (accuracy > 0.0f && accuracy <= ACCEPT_ACCURACY_M) {
                    CityActivity.this.finishLocate();
                }
            }

            @Override // android.location.LocationListener
            public void onStatusChanged(String str, int i, Bundle bundle) {
            }

            @Override // android.location.LocationListener
            public void onProviderEnabled(String str) {
            }

            @Override // android.location.LocationListener
            public void onProviderDisabled(String str) {
            }
        };
        boolean z = false;
        for (String str : new String[]{"network", "fused", "passive", "gps"}) {
            try {
                if (this.lm.isProviderEnabled(str)) {
                    this.lm.requestLocationUpdates(str, 0L, 0.0f, this.locListener, Looper.getMainLooper());
                    z = true;
                }
            } catch (Exception e) {
            }
        }
        return z;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void stopUpdates() {
        if (this.lm != null && this.locListener != null) {
            try {
                this.lm.removeUpdates(this.locListener);
            } catch (Exception e) {
            }
            this.locListener = null;
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        this.ui.removeCallbacksAndMessages(null);
        stopUpdates();
        super.onDestroy();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reverseAndSave(final Location location) {
        this.tvLocate.setText("解析地名…");
        new Thread(new Runnable() { // from class: com.lumina.weather.CityActivity.11
            @Override // java.lang.Runnable
            public void run() {
                try {
                    final Models.City cityReverseGeocode = WeatherApi.reverseGeocode(location.getLatitude(), location.getLongitude());
                    CityActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.CityActivity.11.1
                        @Override // java.lang.Runnable
                        public void run() {
                            int i;
                            int i2 = 0;
                            CityActivity.this.locating = false;
                            CityActivity.this.tvLocate.setText("定位到我的位置");
                            int i3 = 0;
                            while (true) {
                                if (i3 >= CityActivity.this.cities.size()) {
                                    i = -1;
                                    break;
                                } else {
                                    if (((Models.City) CityActivity.this.cities.get(i3)).located) {
                                        i = i3;
                                        break;
                                    }
                                    i3++;
                                }
                            }
                            if (i >= 0) {
                                CityActivity.this.cities.set(i, cityReverseGeocode);
                                i2 = i;
                            } else {
                                if (CityActivity.this.cities.size() >= Prefs.MAX_CITIES) {
                                    CityActivity.this.toast("已满 " + Prefs.MAX_CITIES + " 个城市，请先删除一个");
                                    return;
                                }
                                CityActivity.this.cities.add(1, cityReverseGeocode);
                                i2 = 1;
                            }
                            Prefs prefs = Prefs.get(CityActivity.this);
                            prefs.saveCities(CityActivity.this.cities);
                            prefs.setCurrentIndex(i2);
                            prefs.setCurrentKey(cityReverseGeocode.key());
                            CityActivity.this.toast("已定位到 " + cityReverseGeocode.name);
                            CityActivity.this.setResult(-1);
                            CityActivity.this.finish();
                        }
                    });
                } catch (Exception e) {
                    CityActivity.this.ui.post(new Runnable() { // from class: com.lumina.weather.CityActivity.11.2
                        @Override // java.lang.Runnable
                        public void run() {
                            CityActivity.this.locating = false;
                            CityActivity.this.tvLocate.setText("定位到我的位置");
                            CityActivity.this.toast("定位解析失败，请重试");
                        }
                    });
                }
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(String str) {
        Toast.makeText(this, str, 0).show();
    }
}
