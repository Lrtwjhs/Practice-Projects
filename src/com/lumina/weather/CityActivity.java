package com.lumina.weather;

import android.app.Activity;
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
import com.lumina.weather.util.Locator;
import java.util.ArrayList;
import java.util.Iterator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class CityActivity extends Activity {
    private ArrayList<Models.City> cities;
    private LinearLayout cityList;
    private EditText etSearch;
    private Runnable pendingSearch;
    private LinearLayout searchList;
    private TextView tvLocate;
    private TextView tvMyHeader;
    private TextView tvSearchHeader;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Handler debounce = new Handler(Looper.getMainLooper());
    private Locator locator;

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
        if (this.locator == null) {
            this.locator = new Locator(this, new Locator.Callback() { // from class: com.lumina.weather.CityActivity.9
                @Override // com.lumina.weather.util.Locator.Callback
                public void onProgress(String str) {
                    CityActivity.this.tvLocate.setText(str);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onLocated(Models.City city) {
                    if (CityActivity.this.isFinishing() || CityActivity.this.isDestroyed()) {
                        return;
                    }
                    CityActivity.this.tvLocate.setText("定位到我的位置");
                    CityActivity.this.saveLocated(city);
                }

                @Override // com.lumina.weather.util.Locator.Callback
                public void onError(String str) {
                    CityActivity.this.tvLocate.setText("定位到我的位置");
                    CityActivity.this.toast(str);
                }
            });
        }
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
        int i3 = 0;
        if (i >= 0) {
            this.cities.set(i, city);
            i3 = i;
        } else {
            if (this.cities.size() >= Prefs.MAX_CITIES) {
                toast("已满 " + Prefs.MAX_CITIES + " 个城市，请先删除一个");
                return;
            }
            this.cities.add(1, city);
            i3 = 1;
        }
        Prefs prefs = Prefs.get(this);
        prefs.saveCities(this.cities);
        prefs.setCurrentIndex(i3);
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
