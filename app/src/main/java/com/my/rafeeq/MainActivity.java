package com.my.rafeeq;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.icu.util.IslamicCalendar;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private boolean isSilentMode = false;
    private int waterCups = 0;
    private final int targetCups = 8;
    private int salawatCount = 0;

    private double userLat = 15.3694; // صنعاء افتراضياً
    private double userLon = 44.1910;
    private String cityName = "صنعاء";

    private boolean isBreathing = false;
    private Handler breathHandler = new Handler(Looper.getMainLooper());
    private ObjectAnimator breathAnimator;
    private TextView tvBreathCircle;
    private TextView tvBreathGuide;
    private Button btnStartBreath;

    private final String[] hijriMonths = {
        "مُحَرَّم", "صَفَر", "رَبِيع الأَوَّل", "رَبِيع الآخِر",
        "جُمَادَى الأُولَى", "جُمَادَى الآخِرَة", "رَجَب", "شَعْبَان",
        "رَمَضَان المُبَارَك", "شَوَّال", "ذُو القَعْدَة", "ذُو الحِجَّة"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("RafeeqPrefs", MODE_PRIVATE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACCESS_COARSE_LOCATION}, 101);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            new AlertDialog.Builder(this)
                .setTitle("تفعيل إشعارات رأس الشاشة العائمة")
                .setMessage("ليتمكن التطبيق من إظهار بطاقة الأوامر والنواهي في رأس الشاشة ونطقها بوضوح، يرجى تفعيل خيار (الظهور فوق التطبيقات الأخرى).")
                .setPositiveButton("تفعيل الآن", (d, w) -> {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton("لاحقاً", null)
                .show();
        }

        String todayKey = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        String savedDay = prefs.getString("last_day", "");
        if (!todayKey.equals(savedDay)) {
            prefs.edit().putString("last_day", todayKey)
                        .putInt("water_cups", 0)
                        .putInt("salawat_count", 0).apply();
        }

        isSilentMode = prefs.getBoolean("silent_mode", false);
        waterCups = prefs.getInt("water_cups", 0);
        salawatCount = prefs.getInt("salawat_count", 0);
        userLat = Double.longBitsToDouble(prefs.getLong("lat", Double.doubleToRawLongBits(15.3694)));
        userLon = Double.longBitsToDouble(prefs.getLong("lon", Double.doubleToRawLongBits(44.1910)));
        cityName = prefs.getString("city_name", "صنعاء");

        buildModernUI();
        scheduleSmartDailyCommands();
    }
    private void buildModernUI() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.parseColor("#0B131E"));
        scrollView.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 44, 36, 60);

        // 1. الشريط العلوي
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, 0, 0, 26);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvAppTitle = new TextView(this);
        tvAppTitle.setText("الرفيق اليومي ✨");
        tvAppTitle.setTextColor(Color.parseColor("#FFFFFF"));
        tvAppTitle.setTextSize(24);
        tvAppTitle.setTypeface(null, Typeface.BOLD);

        TextView tvSubTitle = new TextView(this);
        tvSubTitle.setText("مساعدك الصوتي الذكي لتنظيم يومك وصحتك");
        tvSubTitle.setTextColor(Color.parseColor("#94A3B8"));
        tvSubTitle.setTextSize(13);

        titleBox.addView(tvAppTitle);
        titleBox.addView(tvSubTitle);

        final TextView btnSilent = new TextView(this);
        updateSilentButtonUI(btnSilent);
        btnSilent.setTextSize(14);
        btnSilent.setTypeface(null, Typeface.BOLD);
        btnSilent.setPadding(24, 16, 24, 16);
        btnSilent.setOnClickListener(v -> {
            isSilentMode = !isSilentMode;
            prefs.edit().putBoolean("silent_mode", isSilentMode).apply();
            updateSilentButtonUI(btnSilent);
            Toast.makeText(this, isSilentMode ? "الوضع الصامت مُفعّل 🔕" : "النطق الصوتي والرنين مُفعّل 🔔", Toast.LENGTH_SHORT).show();
        });

        topBar.addView(titleBox);
        topBar.addView(btnSilent);
        root.addView(topBar);

        // 2. بطاقة التقويم الهجري والمواسم (رجب -> شعبان -> رمضان)
        LinearLayout hijriCard = createModernCard("#132A2E", "#1E4D4F");
        IslamicCalendar hijriCal = new IslamicCalendar();
        int hDay = hijriCal.get(IslamicCalendar.DAY_OF_MONTH);
        int hMonthIdx = hijriCal.get(IslamicCalendar.MONTH);
        int hYear = hijriCal.get(IslamicCalendar.YEAR);
        String monthName = (hMonthIdx >= 0 && hMonthIdx < 12) ? hijriMonths[hMonthIdx] : "رَجَب";

        TextView tvHijriHeader = new TextView(this);
        tvHijriHeader.setText("🌙  " + hDay + " " + monthName + " " + hYear + " هـ");
        tvHijriHeader.setTextColor(Color.parseColor("#FCD34D"));
        tvHijriHeader.setTextSize(19);
        tvHijriHeader.setTypeface(null, Typeface.BOLD);
        tvHijriHeader.setGravity(Gravity.CENTER);

        TextView tvSeasonMsg = new TextView(this);
        tvSeasonMsg.setTextColor(Color.parseColor("#E2E8F0"));
        tvSeasonMsg.setTextSize(14);
        tvSeasonMsg.setLineSpacing(8f, 1.15f);
        tvSeasonMsg.setGravity(Gravity.CENTER);
        tvSeasonMsg.setPadding(0, 12, 0, 16);

        if (hMonthIdx == 6) {
            int daysToRamadan = (30 - hDay) + 30;
            tvSeasonMsg.setText("نحن في شهر رجب الحرام 🌱\nالأوامر: أكثر من الاستغفار وصيام النوافل.\nالنواهي: تجنب الغفلة وتأخير الصلوات.\n⏳ متبقي تقريباً " + daysToRamadan + " يوماً على رمضان!");
        } else if (hMonthIdx == 7) {
            int daysToRamadan = (30 - hDay);
            tvSeasonMsg.setText("نحن في شهر شعبان المبارك 🌿\nالأوامر: عوّد نفسك على تلاوة القرآن وقيام الليل.\n⏳ متبقي " + daysToRamadan + " يوماً لاستقبال رمضان!");
        } else if (hMonthIdx == 8) {
            tvSeasonMsg.setText("شهر رمضان المبارك ✨\nالأوامر: اشرب الماء بانتظام بين الإفطار والسحور، وأكثر من الذكر.");
        } else {
            tvSeasonMsg.setText("استثمر يومك بالطاعة والنشاط، والتزم بأوامر ونواهي الرفيق اليومي.");
        }

        Button btnTestBanner = createActionButton("تجربة الإطار العائم والصوت الناطق الآن 🔊", "#F59E0B", "#0B131E");
        btnTestBanner.setOnClickListener(v -> triggerInstantTestBanner());

        hijriCard.addView(tvHijriHeader);
        hijriCard.addView(tvSeasonMsg);
        hijriCard.addView(btnTestBanner);
        root.addView(hijriCard);

        // 3. بطاقة مواقيت الصلاة الخمس الدقيقة حسب الموقع
        LinearLayout prayerCard = createModernCard("#142238", "#2563EB");
        LinearLayout prayerHeaderRow = new LinearLayout(this);
        prayerHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        prayerHeaderRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView tvPrayerTitle = new TextView(this);
        tvPrayerTitle.setText("🕌 مواقيت الصلاة (" + cityName + ")");
        tvPrayerTitle.setTextColor(Color.parseColor("#93C5FD"));
        tvPrayerTitle.setTextSize(17);
        tvPrayerTitle.setTypeface(null, Typeface.BOLD);
        tvPrayerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnUpdateLoc = new TextView(this);
        btnUpdateLoc.setText("تحديث الموقع 📍");
        btnUpdateLoc.setTextColor(Color.parseColor("#FCD34D"));
        btnUpdateLoc.setTextSize(12);
        btnUpdateLoc.setPadding(16, 10, 16, 10);
        GradientDrawable locBg = new GradientDrawable();
        locBg.setColor(Color.parseColor("#1E3A8A"));
        locBg.setCornerRadius(14f);
        btnUpdateLoc.setBackground(locBg);

        prayerHeaderRow.addView(tvPrayerTitle);
        prayerHeaderRow.addView(btnUpdateLoc);
        prayerCard.addView(prayerHeaderRow);

        final TextView tvPrayerTimesGrid = new TextView(this);
        tvPrayerTimesGrid.setTextColor(Color.parseColor("#F8FAFC"));
        tvPrayerTimesGrid.setTextSize(15);
        tvPrayerTimesGrid.setLineSpacing(10f, 1.2f);
        tvPrayerTimesGrid.setPadding(0, 14, 0, 8);
        tvPrayerTimesGrid.setText(calculateAndSchedulePrayers());
        prayerCard.addView(tvPrayerTimesGrid);

        btnUpdateLoc.setOnClickListener(v -> {
            updateLocationFromGPS();
            tvPrayerTitle.setText("🕌 مواقيت الصلاة (" + cityName + ")");
            tvPrayerTimesGrid.setText(calculateAndSchedulePrayers());
        });

        root.addView(prayerCard);
        // 4. بطاقة تمرين التنفس التفاعلي
        LinearLayout breathCard = createModernCard("#151F30", "#283854");
        TextView tvBreathTitle = new TextView(this);
        tvBreathTitle.setText("🌬️ تمرين التنفس والهدوء العميق");
        tvBreathTitle.setTextColor(Color.parseColor("#38BDF8"));
        tvBreathTitle.setTextSize(17);
        tvBreathTitle.setTypeface(null, Typeface.BOLD);
        tvBreathTitle.setGravity(Gravity.CENTER);

        tvBreathGuide = new TextView(this);
        tvBreathGuide.setText("يخفف التوتر والقلق ويهيئ جسمك للنوم العميق");
        tvBreathGuide.setTextColor(Color.parseColor("#CBD5E1"));
        tvBreathGuide.setTextSize(13);
        tvBreathGuide.setGravity(Gravity.CENTER);
        tvBreathGuide.setPadding(0, 8, 0, 24);

        tvBreathCircle = new TextView(this);
        tvBreathCircle.setText("ابدأ");
        tvBreathCircle.setTextColor(Color.parseColor("#FFFFFF"));
        tvBreathCircle.setTextSize(18);
        tvBreathCircle.setTypeface(null, Typeface.BOLD);
        tvBreathCircle.setGravity(Gravity.CENTER);
        GradientDrawable circleShape = new GradientDrawable();
        circleShape.setShape(GradientDrawable.OVAL);
        circleShape.setColor(Color.parseColor("#0284C7"));
        circleShape.setStroke(6, Color.parseColor("#7DD3FC"));
        tvBreathCircle.setBackground(circleShape);
        LinearLayout.LayoutParams circleParams = new LinearLayout.LayoutParams(210, 210);
        circleParams.gravity = Gravity.CENTER;
        circleParams.setMargins(0, 12, 0, 28);
        tvBreathCircle.setLayoutParams(circleParams);

        btnStartBreath = createActionButton("بدء جلسة التنفس (شهيق / زفير)", "#0284C7", "#FFFFFF");
        btnStartBreath.setOnClickListener(v -> toggleBreathingExercise());

        breathCard.addView(tvBreathTitle);
        breathCard.addView(tvBreathGuide);
        breathCard.addView(tvBreathCircle);
        breathCard.addView(btnStartBreath);
        root.addView(breathCard);

        // 5. بطاقة شرب الماء اليومي
        LinearLayout waterCard = createModernCard("#112233", "#1D4ED8");
        TextView tvWaterTitle = new TextView(this);
        tvWaterTitle.setText("💧 متابعة شرب الماء (الهدف 2000 مل)");
        tvWaterTitle.setTextColor(Color.parseColor("#60A5FA"));
        tvWaterTitle.setTextSize(17);
        tvWaterTitle.setTypeface(null, Typeface.BOLD);

        final TextView tvWaterStatus = new TextView(this);
        int remainingMl = Math.max(0, (targetCups - waterCups) * 250);
        tvWaterStatus.setText("شربت اليوم: " + waterCups + " من " + targetCups + " أكواب (" + (waterCups * 250) + " مل)\nالمتبقي لهدفك اليومي: " + remainingMl + " مل");
        tvWaterStatus.setTextColor(Color.parseColor("#E2E8F0"));
        tvWaterStatus.setTextSize(14);
        tvWaterStatus.setLineSpacing(6f, 1.15f);
        tvWaterStatus.setPadding(0, 10, 0, 14);

        final ProgressBar waterProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        waterProgress.setMax(targetCups);
        waterProgress.setProgress(waterCups);
        LinearLayout.LayoutParams progParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 24);
        progParams.setMargins(0, 0, 0, 18);
        waterProgress.setLayoutParams(progParams);

        Button btnAddWater = createActionButton("+ شربت كوب ماء الآن (250 مل) 🥤", "#2563EB", "#FFFFFF");
        btnAddWater.setOnClickListener(v -> {
            waterCups++;
            prefs.edit().putInt("water_cups", waterCups).apply();
            int rem = Math.max(0, (targetCups - waterCups) * 250);
            tvWaterStatus.setText("شربت اليوم: " + waterCups + " من " + targetCups + " أكواب (" + (waterCups * 250) + " مل)\nالمتبقي لهدفك اليومي: " + rem + " مل");
            waterProgress.setProgress(Math.min(waterCups, targetCups));
            Toast.makeText(this, "صحة وعافية! تم تسجيل كوب ماء 💧", Toast.LENGTH_SHORT).show();
        });

        waterCard.addView(tvWaterTitle);
        waterCard.addView(tvWaterStatus);
        waterCard.addView(waterProgress);
        waterCard.addView(btnAddWater);
        root.addView(waterCard);

        // 6. بطاقة الصلاة على النبي ﷺ
        LinearLayout salawatCard = createModernCard("#1F1B2E", "#5B21B6");
        TextView tvSalawatTitle = new TextView(this);
        tvSalawatTitle.setText("📿 ورد الصلاة على النبي ﷺ");
        tvSalawatTitle.setTextColor(Color.parseColor("#C4B5FD"));
        tvSalawatTitle.setTextSize(17);
        tvSalawatTitle.setTypeface(null, Typeface.BOLD);

        final TextView tvSalawatSub = new TextView(this);
        tvSalawatSub.setText("اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ\nعدد صلواتك اليوم: " + salawatCount);
        tvSalawatSub.setTextColor(Color.parseColor("#EDE9FE"));
        tvSalawatSub.setTextSize(15);
        tvSalawatSub.setLineSpacing(8f, 1.15f);
        tvSalawatSub.setPadding(0, 10, 0, 16);

        Button btnAddSalawat = createActionButton("صلَّى اللهُ عليهِ وسلَّم (+1) ✨", "#7C3AED", "#FFFFFF");
        btnAddSalawat.setOnClickListener(v -> {
            salawatCount++;
            prefs.edit().putInt("salawat_count", salawatCount).apply();
            tvSalawatSub.setText("اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ\nعدد صلواتك اليوم: " + salawatCount);
            vibrateGentle(30);
        });

        salawatCard.addView(tvSalawatTitle);
        salawatCard.addView(tvSalawatSub);
        salawatCard.addView(btnAddSalawat);
        root.addView(salawatCard);

        // 7. بطاقة منظومة الأوامر والنواهي اليومية الناطقة
        LinearLayout commandsCard = createModernCard("#161E29", "#334155");
        TextView tvCmdTitle = new TextView(this);
        tvCmdTitle.setText("📢 الأوامر والنواهي المجدولة تلقائياً");
        tvCmdTitle.setTextColor(Color.parseColor("#34D399"));
        tvCmdTitle.setTextSize(17);
        tvCmdTitle.setTypeface(null, Typeface.BOLD);
        tvCmdTitle.setPadding(0, 0, 0, 14);
        commandsCard.addView(tvCmdTitle);

        commandsCard.addView(createScheduleItemRow("💧 أوامر شرب الماء الدورية", "كل ساعتين: اشرب كوب ماء (250 مل) ولا تهمل ترطيب جسمك", 401, "💧 أمر شرب الماء", "اشرب كوباً من الماء الآن مئتان وخمسون ملليلتر، ولا تهمل ترطيب جسمك."));
        commandsCard.addView(createScheduleItemRow("🚶‍♂️ نهي عن الجلوس الطويل + أمر الحركة", "تنبيه نشط: قم وتحرك وامشِ دقيقتين لتنشيط دورتك الدموية", 402, "🚶‍♂️ تنبيه الحركة والمشي", "طال جلوسك، لا تبقَ جالساً لفترة طويلة، قم وتحرك وامشِ لدقيقتين الآن."));
        commandsCard.addView(createScheduleItemRow("🌬️ أمر التنفس وتخفيف التوتر", "خذ 3 أنفاس عميقة وتجنب التوتر والانفعال", 403, "🌬️ لحظة تنفس وهدوء", "توقف قليلاً، لا تتوتر، اسحب نفساً عميقاً وأخرجه ببطء لتجديد طاقتك."));
        commandsCard.addView(createScheduleItemRow("🍽️ أوامر ونواهي الوجبات الصحية", "الإفطار 08:00 | الغداء 14:00 | نهي عن الأكل المتأخر ليلاً", 404, "🍽️ توجيه الوجبات الصحية", "تناول وجبتك الصحية بانتظام، وتجنب الأكل الدسم المتأخر قبل النوم."));
        commandsCard.addView(createScheduleItemRow("😴 أمر النوم المبكر ونهي السهر", "موعد الراحة 10:30 م: أغلق الهاتف ونم مبكراً", 405, "😴 موعد النوم المبكر", "حان وقت النوم، لا تسهر طويلاً، أغلق شاشة الهاتف واستعد لراحة جسمك."));
        commandsCard.addView(createScheduleItemRow("📿 أمر الصلاة على النبي ﷺ", "تذكير دوري: صلِّ على الحبيب المصطفى ﷺ ولا تغفل عن ذكر الله", 406, "📿 صلِّ على الحبيب ﷺ", "اللهم صلِّ وسلم على نبينا محمد، لا تغفل عن ذكر الله والصلاة على رسوله."));

        root.addView(commandsCard);

        scrollView.addView(root);
        setContentView(scrollView);
    }

    private void updateLocationFromGPS() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 102);
                Toast.makeText(this, "يرجى السماح بصلاحية الموقع ثم الضغط مرة أخرى", Toast.LENGTH_SHORT).show();
                return;
            }
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                Location loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (loc == null) loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (loc != null) {
                    userLat = loc.getLatitude();
                    userLon = loc.getLongitude();
                    cityName = "موقعك الحالي";
                    prefs.edit()
                        .putLong("lat", Double.doubleToRawLongBits(userLat))
                        .putLong("lon", Double.doubleToRawLongBits(userLon))
                        .putString("city_name", cityName)
                        .apply();
                    Toast.makeText(this, "تم تحديث مواقيت الصلاة حسب موقعك ✓", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "تم ضبط المواقيت على إحداثيات صنعاء الافتراضية", Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "تم استخدام الإحداثيات المحفوظة", Toast.LENGTH_SHORT).show();
        }
    }

    private String calculateAndSchedulePrayers() {
        Calendar cal = Calendar.getInstance();
        int dayOfYear = cal.get(Calendar.DAY_OF_YEAR);
        double tz = cal.getTimeZone().getRawOffset() / 3600000.0;

        // حساب زاوية ميل الشمس ومعادلة الوقت بدقة فلكية
        double d = dayOfYear - 81;
        double decl = Math.toRadians(23.45 * Math.sin(Math.toRadians((360.0 / 365.0) * d)));
        double b = Math.toRadians((360.0 / 365.0) * d);
        double eqTime = (9.87 * Math.sin(2 * b) - 7.53 * Math.cos(b) - 1.5 * Math.sin(b)) / 60.0;

        double noon = 12.0 + tz - (userLon / 15.0) - eqTime;
        double latRad = Math.toRadians(userLat);

        double fajrDiff = computeHourAngle(latRad, decl, Math.toRadians(-18.0));
        double ishaDiff = computeHourAngle(latRad, decl, Math.toRadians(-17.0));
        double maghribDiff = computeHourAngle(latRad, decl, Math.toRadians(-0.833));

        double asrShadow = 1.0 + Math.tan(Math.abs(latRad - decl));
        double asrAngle = Math.atan(1.0 / asrShadow);
        double asrDiff = computeHourAngle(latRad, decl, asrAngle);

        double fajrTime = noon - fajrDiff;
        double dhuhrTime = noon + (2.0 / 60.0);
        double asrTime = noon + asrDiff;
        double maghribTime = noon + maghribDiff;
        double ishaTime = noon + ishaDiff;

        schedulePrayerByDouble(501, fajrTime, "🕌 صلاة الفجر", "حان الآن موعد صلاة الفجر، الصلاة خير من النوم.");
        schedulePrayerByDouble(502, dhuhrTime, "🕌 صلاة الظهر", "حان الآن موعد صلاة الظهر، أقم صلاتك يبارك الله في يومك.");
        schedulePrayerByDouble(503, asrTime, "🕌 صلاة العصر", "حان الآن موعد صلاة العصر، حافظ على الصلاة الوسطى.");
        schedulePrayerByDouble(504, maghribTime, "🕌 صلاة المغرب", "حان الآن موعد صلاة المغرب، أذن المغرب.");
        schedulePrayerByDouble(505, ishaTime, "🕌 صلاة العشاء", "حان الآن موعد صلاة العشاء، أقم صلاتك قبل أن تنام.");

        return "🌅 الفجر:   " + formatDoubleTime(fajrTime) + "     |     ☀️ الظهر:   " + formatDoubleTime(dhuhrTime) + "\n" +
               "🌤️ العصر:  " + formatDoubleTime(asrTime) + "     |     🌇 المغرب: " + formatDoubleTime(maghribTime) + "\n" +
               "🌙 العشاء: " + formatDoubleTime(ishaTime);
    }

    private double computeHourAngle(double latRad, double decl, double angleRad) {
        double cosH = (Math.sin(angleRad) - Math.sin(latRad) * Math.sin(decl)) / (Math.cos(latRad) * Math.cos(decl));
        if (cosH > 1.0) cosH = 1.0;
        if (cosH < -1.0) cosH = -1.0;
        return Math.toDegrees(Math.acos(cosH)) / 15.0;
    }

    private String formatDoubleTime(double timeHours) {
        int h = (int) Math.floor(timeHours);
        int m = (int) Math.round((timeHours - h) * 60.0);
        if (m == 60) { h++; m = 0; }
        h = (h + 24) % 24;
        String ampm = (h >= 12) ? "م" : "ص";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.US, "%02d:%02d %s", h12, m, ampm);
    }

    private void schedulePrayerByDouble(int reqCode, double timeHours, String title, String msg) {
        int h = (int) Math.floor(timeHours);
        int m = (int) Math.round((timeHours - h) * 60.0);
        if (m == 60) { h++; m = 0; }
        h = (h + 24) % 24;
        scheduleExactNotification(reqCode, h, m, title, msg);
    }

    private LinearLayout createScheduleItemRow(String title, String sub, int reqCode, String notifTitle, String notifBody) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(20, 18, 20, 18);
        GradientDrawable rowBg = new GradientDrawable();
        rowBg.setColor(Color.parseColor("#0F172A"));
        rowBg.setCornerRadius(18f);
        row.setBackground(rowBg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 8, 0, 8);
        row.setLayoutParams(params);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextColor(Color.parseColor("#F8FAFC"));
        tvT.setTextSize(15);
        tvT.setTypeface(null, Typeface.BOLD);

        TextView tvS = new TextView(this);
        tvS.setText(sub);
        tvS.setTextColor(Color.parseColor("#94A3B8"));
        tvS.setTextSize(12);
        tvS.setPadding(0, 4, 0, 0);

        textCol.addView(tvT);
        textCol.addView(tvS);

        TextView btnSetTime = new TextView(this);
        btnSetTime.setText("تعديل ⏰");
        btnSetTime.setTextColor(Color.parseColor("#38BDF8"));
        btnSetTime.setTextSize(13);
        btnSetTime.setTypeface(null, Typeface.BOLD);
        btnSetTime.setPadding(18, 12, 18, 12);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(Color.parseColor("#1E293B"));
        btnBg.setCornerRadius(14f);
        btnSetTime.setBackground(btnBg);

        btnSetTime.setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            new TimePickerDialog(this, (view, hourOfDay, minute) -> {
                scheduleExactNotification(reqCode, hourOfDay, minute, notifTitle, notifBody);
                String formatted = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
                tvS.setText("موعد التوجيه الصوتي المفعّل يومياً: " + formatted);
                Toast.makeText(this, "تم ضبط التوجيه الصوتي على الساعة " + formatted + " ✓", Toast.LENGTH_SHORT).show();
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show();
        });

        row.addView(textCol);
        row.addView(btnSetTime);
        return row;
    }

    private void toggleBreathingExercise() {
        if (isBreathing) {
            isBreathing = false;
            breathHandler.removeCallbacksAndMessages(null);
            if (breathAnimator != null) breathAnimator.cancel();
            tvBreathCircle.setScaleX(1f);
            tvBreathCircle.setScaleY(1f);
            tvBreathCircle.setText("ابدأ");
            tvBreathGuide.setText("تم إيقاف الجلسة. خذ راحتك ✨");
            btnStartBreath.setText("بدء جلسة التنفس (شهيق / زفير)");
        } else {
            isBreathing = true;
            btnStartBreath.setText("إيقاف الجلسة ⏹️");
            runBreathCycle();
        }
    }

    private void runBreathCycle() {
        if (!isBreathing) return;
        tvBreathCircle.setText("شهيق 🌬️");
        tvBreathGuide.setText("اسحب النفس ببطء وعمق من أنفك (4 ثوانٍ)...");
        vibrateGentle(60);
        animateCircle(1.0f, 1.45f, 4000);

        breathHandler.postDelayed(() -> {
            if (!isBreathing) return;
            tvBreathCircle.setText("اثبت ✨");
            tvBreathGuide.setText("احبس النفس بهدوء في صدرك (4 ثوانٍ)...");
            vibrateGentle(40);

            breathHandler.postDelayed(() -> {
                if (!isBreathing) return;
                tvBreathCircle.setText("زفير 🍃");
                tvBreathGuide.setText("أخرج النفس ببطء من فمك وأرخِ كتفيك (6 ثوانٍ)...");
                vibrateGentle(80);
                animateCircle(1.45f, 1.0f, 6000);

                breathHandler.postDelayed(this::runBreathCycle, 6000);
            }, 4000);
        }, 4000);
    }

    private void animateCircle(float from, float to, long duration) {
        if (breathAnimator != null) breathAnimator.cancel();
        PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, from, to);
        PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, from, to);
        breathAnimator = ObjectAnimator.ofPropertyValuesHolder(tvBreathCircle, scaleX, scaleY);
        breathAnimator.setDuration(duration);
        breathAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        breathAnimator.start();
    }

    private void vibrateGentle(long ms) {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null && v.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(ms);
            }
        }
    }

        private void triggerInstantTestBanner() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }

        boolean fastMode = !prefs.getBoolean("fast_demo_mode", false);
        prefs.edit().putBoolean("fast_demo_mode", fastMode).apply();

        int rem = Math.max(0, (targetCups - waterCups) * 250);
        Intent intent = new Intent(this, BannerOverlayService.class);
        intent.putExtra("title", "💧 أمر شرب الماء");
        intent.putExtra("message", "اشرب كوباً من الماء الآن، المتبقي لك اليوم " + rem + " ملليلتر. ولا تهمل ترطيب جسمك.");
        intent.putExtra("audio", "water");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }

        if (fastMode) {
            ReminderReceiver.scheduleNextPeriodicAlarm(this, 60 * 1000L);
            Toast.makeText(this, "تم تفعيل وضع التصوير: سيصلك إشعار صوتي كل دقيقة حتى لو أغلقت التطبيق 🎬", Toast.LENGTH_LONG).show();
        } else {
            ReminderReceiver.scheduleNextPeriodicAlarm(this, 15 * 60 * 1000L);
            Toast.makeText(this, "تم الرجوع للوضع الطبيعي: إشعار كل 15 دقيقة ⏰", Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleSmartDailyCommands() {
        boolean fastMode = prefs.getBoolean("fast_demo_mode", false);
        long delay = fastMode ? (60 * 1000L) : (15 * 60 * 1000L);
        ReminderReceiver.scheduleNextPeriodicAlarm(this, delay);
    }

    private void scheduleExactNotification(int reqCode, int hour, int minute, String title, String message) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra("id", reqCode);
        intent.putExtra("title", title);
        intent.putExtra("message", message);
        intent.putExtra("is_periodic", false);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, reqCode, intent, flags);

        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pendingIntent);
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pendingIntent);
        }
    }

    private void updateSilentButtonUI(TextView btn) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(50f);
        if (isSilentMode) {
            btn.setText("صامت 🔕");
            btn.setTextColor(Color.parseColor("#FCA5A5"));
            shape.setColor(Color.parseColor("#3F1D24"));
            shape.setStroke(2, Color.parseColor("#EF4444"));
        } else {
            btn.setText("رنين 🔔");
            btn.setTextColor(Color.parseColor("#6EE7B7"));
            shape.setColor(Color.parseColor("#132E25"));
            shape.setStroke(2, Color.parseColor("#10B981"));
        }
        btn.setBackground(shape);
    }

    private LinearLayout createModernCard(String bgColor, String strokeColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(32, 30, 32, 30);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor(bgColor));
        shape.setCornerRadius(28f);
        shape.setStroke(2, Color.parseColor(strokeColor));
        card.setBackground(shape);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, 26);
        card.setLayoutParams(params);
        return card;
    }

    private Button createActionButton(String text, String bgColor, String textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(Color.parseColor(textColor));
        btn.setTextSize(14);
        btn.setAllCaps(false);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setPadding(20, 20, 20, 20);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor(bgColor));
        shape.setCornerRadius(20f);
        btn.setBackground(shape);
        return btn;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isBreathing = false;
        breathHandler.removeCallbacksAndMessages(null);
    }
}