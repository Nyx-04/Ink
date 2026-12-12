package com.nyx.ink;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    private FrameLayout root;
    private ImageView bgImage;
    private View bgTint;
    private View homeScreen, notesScreen, infoScreen, settingsScreen, editorScreen;
    private InkCanvasView canvasView;
    private EditText titleInput;
    private TextView zoomLabel, saveBtn, undoBtn, redoBtn;
    private SeekBar sizeSlider;
    private LinearLayout brushPopup, colorPopup, textPopup, layersPopup, layersList, notesList;
    private View btnBrush, btnEraser, btnColor, btnText, btnLayers, colorDot;
    private String currentProjectId = null;
    private SharedPreferences prefs;
    private ToneGenerator toneGen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ink_prefs", MODE_PRIVATE);
        try { toneGen = new ToneGenerator(AudioManager.STREAM_SYSTEM, 35); } catch (Exception ignored) {}

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFFE9E8E4);
        bgImage = new ImageView(this);
        bgImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bgImage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bgTint = new View(this);
        root.addView(bgTint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyCustomBackground();

        setContentView(root);
        homeScreen = buildHome();
        notesScreen = buildNotes();
        infoScreen = buildInfo();
        settingsScreen = buildSettings();
        editorScreen = buildEditor();
        root.addView(homeScreen);
        root.addView(notesScreen);
        root.addView(infoScreen);
        root.addView(settingsScreen);
        root.addView(editorScreen);
        showScreen(homeScreen);
        applyCustomBackground();
    }


    private void applyAdaptiveTextColors(View v, boolean dark) {
        if (v instanceof TextView && !(v instanceof EditText)) {
            TextView tv = (TextView) v;
            if (tv.getBackground() == null) {
                int cur = tv.getCurrentTextColor();
                if (dark) {
                    if (cur == 0xFF285884) tv.setTextColor(0xFF8EC5FC);
                    else if (cur == 0xFF3A3A3C) tv.setTextColor(0xFFFFFFFF);
                    else if (cur == 0xFF6E6D68) tv.setTextColor(0xFFDCDCE0);
                } else {
                    if (cur == 0xFF8EC5FC) tv.setTextColor(0xFF285884);
                    else if (cur == 0xFFFFFFFF) tv.setTextColor(0xFF3A3A3C);
                    else if (cur == 0xFFDCDCE0) tv.setTextColor(0xFF6E6D68);
                }
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) applyAdaptiveTextColors(vg.getChildAt(i), dark);
        }
    }

    private boolean isBgDark(Bitmap bmp, int overlayOpacity) {
        if (bmp == null || overlayOpacity >= 65) return false;
        long sum = 0; int count = 0;
        int stepX = Math.max(1, bmp.getWidth() / 20);
        int stepY = Math.max(1, bmp.getHeight() / 20);
        for (int x = 0; x < bmp.getWidth(); x += stepX) {
            for (int y = 0; y < bmp.getHeight(); y += stepY) {
                int c = bmp.getPixel(x, y);
                sum += 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
                count++;
            }
        }
        double avgBmp = count > 0 ? (double) sum / count : 230.0;
        double f = overlayOpacity / 100.0;
        return (avgBmp * (1.0 - f) + 233.0 * f) < 135.0;
    }

    private void updateThemeMode(boolean dark) {
        if (root != null) applyAdaptiveTextColors(root, dark);
        if (titleInput != null) titleInput.setTextColor(dark ? 0xFFFFFFFF : 0xFF3A3A3C);
        View topBar = root != null ? root.findViewById(9001) : null;
        View botBar = root != null ? root.findViewById(9002) : null;
        if (topBar != null) topBar.setBackgroundColor(dark ? 0xFF1C1C1E : 0xFFE9E8E4);
        if (botBar != null) botBar.setBackgroundColor(dark ? 0xFF1C1C1E : 0xFFE9E8E4);
    }

    private void applyCustomBackground() {
        File bgFile = new File(getFilesDir(), "custom_bg.png");
        int opacity = prefs.getInt("bg_opacity", 75);
        if (bgFile.exists()) {
            Bitmap bmp = BitmapFactory.decodeFile(bgFile.getAbsolutePath());
            if (bmp != null) {
                bgImage.setImageBitmap(bmp);
                bgImage.setVisibility(View.VISIBLE);
                int alpha = Math.round((opacity / 100f) * 245f);
                bgTint.setBackgroundColor(Color.argb(alpha, 0xE9, 0xE8, 0xE4));
                bgTint.setVisibility(View.VISIBLE);
                updateThemeMode(isBgDark(bmp, opacity));
                return;
            }
        }
        bgImage.setVisibility(View.GONE);
        bgTint.setVisibility(View.GONE);
        updateThemeMode(false);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 101 && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                InputStream is = getContentResolver().openInputStream(data.getData());
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                if (bmp != null) {
                    int maxDim = 1440;
                    if (bmp.getWidth() > maxDim || bmp.getHeight() > maxDim) {
                        float r = Math.min((float) maxDim / bmp.getWidth(), (float) maxDim / bmp.getHeight());
                        bmp = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * r), Math.round(bmp.getHeight() * r), true);
                    }
                    FileOutputStream fos = new FileOutputStream(new File(getFilesDir(), "custom_bg.png"));
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                    fos.close();
                    applyCustomBackground();
                }
            } catch (Exception ignored) {}
        }
    }

    private void tapSound() {
        if (prefs.getBoolean("sound", true) && toneGen != null) {
            try { toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 22); } catch (Exception ignored) {}
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable boxBg(int fill, int stroke, int strokeDp, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (strokeDp > 0) d.setStroke(dp(strokeDp), stroke);
        d.setCornerRadius(dp(1) * radiusDp);
        return d;
    }

    private void showScreen(View target) {
        closePopups();
        homeScreen.setVisibility(target == homeScreen ? View.VISIBLE : View.GONE);
        notesScreen.setVisibility(target == notesScreen ? View.VISIBLE : View.GONE);
        infoScreen.setVisibility(target == infoScreen ? View.VISIBLE : View.GONE);
        settingsScreen.setVisibility(target == settingsScreen ? View.VISIBLE : View.GONE);
        editorScreen.setVisibility(target == editorScreen ? View.VISIBLE : View.GONE);
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFC8C7C2);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private LinearLayout screenHeader(String titleText) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, 0, 0, dp(14));
        TextView back = new TextView(this);
        back.setText("\u2190");
        back.setTextColor(0xFF285884);
        back.setTextSize(26);
        back.setPadding(0, 0, dp(14), 0);
        back.setOnClickListener(v -> { tapSound(); showScreen(homeScreen); });
        h.addView(back);
        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextColor(0xFF285884);
        t.setTextSize(25);
        h.addView(t);
        return h;
    }

    private View buildHome() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(22), dp(28), dp(22), dp(22));
        InkLogoView logo = new InkLogoView(this);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(146), dp(66)));
        p.addView(logo);
        p.addView(divider());

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        cards.setPadding(0, dp(20), 0, 0);
        cards.addView(homeCard("My notes", () -> { tapSound(); openNotes(); }));
        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(1, dp(12)));
        cards.addView(gap);
        cards.addView(homeCard("New project", () -> { tapSound(); openEditor(null); }));
        p.addView(cards);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        p.addView(spacer);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);

        TextView infoBtn = new TextView(this);
        infoBtn.setText("i");
        infoBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        infoBtn.setTextSize(20);
        infoBtn.setTextColor(0xFF3A3A3C);
        infoBtn.setGravity(Gravity.CENTER);
        infoBtn.setBackground(boxBg(0xFFF2F1ED, 0xFFC8C7C2, 1, 22));
        infoBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        infoBtn.setOnClickListener(v -> { tapSound(); showScreen(infoScreen); });
        footer.addView(infoBtn);

        View fSpace = new View(this);
        fSpace.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        footer.addView(fSpace);

        TextView setBtn = new TextView(this);
        setBtn.setText("\u2699");
        setBtn.setTextSize(20);
        setBtn.setTextColor(0xFF3A3A3C);
        setBtn.setGravity(Gravity.CENTER);
        setBtn.setBackground(boxBg(0xFFF2F1ED, 0xFFC8C7C2, 1, 22));
        setBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        setBtn.setOnClickListener(v -> { tapSound(); showScreen(settingsScreen); });
        footer.addView(setBtn);

        p.addView(footer);
        return p;
    }

    private TextView homeCard(String label, Runnable onClick) {
        TextView c = new TextView(this);
        c.setText(label);
        c.setTextSize(19);
        c.setTextColor(0xFF3A3A3C);
        c.setPadding(dp(18), dp(20), dp(18), dp(20));
        c.setBackground(boxBg(0xFFF2F1ED, 0xFFCECDC8, 1, 2));
        c.setOnClickListener(v -> onClick.run());
        return c;
    }

    private View buildInfo() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(22), dp(28), dp(22), dp(22));
        p.addView(screenHeader("Info"));
        p.addView(divider());
        p.addView(infoSection("ABOUT", "A simple tool for drawing and taking notes."));
        p.addView(divider());
        p.addView(infoSection("CREDITS AND LICENSE", "Designed and built by Nyx-04\n\u00A9 2026 Nyx-04 \u2022 PolyForm Noncommercial License 1.0.0"));
        p.addView(divider());

        TextView ver = new TextView(this);
        ver.setText("v 2.0");
        ver.setTextSize(14);
        ver.setTextColor(0xFF6E6D68);
        ver.setPadding(0, dp(20), 0, 0);
        p.addView(ver);
        return p;
    }

    private LinearLayout infoSection(String label, String body) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(0, dp(18), 0, dp(18));
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(11);
        l.setTextColor(0xFF6E6D68);
        l.setPadding(0, 0, 0, dp(8));
        TextView b = new TextView(this);
        b.setText(body);
        b.setTextSize(16);
        b.setTextColor(0xFF3A3A3C);
        b.setLineSpacing(dp(4), 1f);
        s.addView(l);
        s.addView(b);
        return s;
    }

    private View buildSettings() {
        ScrollView sv = new ScrollView(this);
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(22), dp(28), dp(22), dp(22));
        p.addView(screenHeader("Settings"));
        p.addView(divider());

        p.addView(prefGroup("DEFAULT BRUSH", "brush", new String[]{"Pen", "Highlighter", "Airbrush", "Brush"}, "Pen"));
        p.addView(divider());
        p.addView(prefGroup("DEFAULT SIZE", "sizelabel", new String[]{"Thin", "Medium", "Bold"}, "Medium"));
        p.addView(divider());
        p.addView(prefGroup("DEFAULT FONT", "font", new String[]{"sans", "serif", "mono", "cursive"}, "sans"));
        p.addView(divider());
        p.addView(prefGroup("BUTTON SOUNDS", "soundlabel", new String[]{"On", "Off"}, "On"));
        p.addView(divider());

        LinearLayout bgBox = new LinearLayout(this);
        bgBox.setOrientation(LinearLayout.VERTICAL);
        bgBox.setPadding(0, dp(14), 0, dp(14));
        TextView bgLbl = new TextView(this);
        bgLbl.setText("CUSTOM BACKGROUND");
        bgLbl.setTextSize(11);
        bgLbl.setTextColor(0xFF6E6D68);
        bgLbl.setPadding(0, 0, 0, dp(8));
        bgBox.addView(bgLbl);

        LinearLayout bgRow = new LinearLayout(this);
        bgRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pickBgBtn = new TextView(this);
        pickBgBtn.setText("Gallery image");
        pickBgBtn.setTextSize(13);
        pickBgBtn.setTextColor(0xFF285884);
        pickBgBtn.setGravity(Gravity.CENTER);
        pickBgBtn.setPadding(dp(4), dp(10), dp(4), dp(10));
        pickBgBtn.setBackground(boxBg(0xFFF2F1ED, 0xFFCECDC8, 1, 2));
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pickLp.setMargins(0, 0, dp(8), 0);
        pickBgBtn.setLayoutParams(pickLp);
        pickBgBtn.setOnClickListener(v -> {
            tapSound();
            Intent pick = new Intent(Intent.ACTION_PICK);
            pick.setType("image/*");
            startActivityForResult(pick, 101);
        });
        bgRow.addView(pickBgBtn);

        TextView resetBgBtn = new TextView(this);
        resetBgBtn.setText("Reset");
        resetBgBtn.setTextSize(13);
        resetBgBtn.setTextColor(0xFF3A3A3C);
        resetBgBtn.setGravity(Gravity.CENTER);
        resetBgBtn.setPadding(dp(4), dp(10), dp(4), dp(10));
        resetBgBtn.setBackground(boxBg(0xFFF2F1ED, 0xFFCECDC8, 1, 2));
        resetBgBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resetBgBtn.setOnClickListener(v -> {
            tapSound();
            File f = new File(getFilesDir(), "custom_bg.png");
            if (f.exists()) f.delete();
            applyCustomBackground();
        });
        bgRow.addView(resetBgBtn);
        bgBox.addView(bgRow);

        TextView ovLbl = new TextView(this);
        ovLbl.setText("PAPER OVERLAY OPACITY");
        ovLbl.setTextSize(11);
        ovLbl.setTextColor(0xFF6E6D68);
        ovLbl.setPadding(0, dp(12), 0, dp(4));
        bgBox.addView(ovLbl);

        SeekBar bgSlider = new SeekBar(this);
        bgSlider.setMax(100);
        bgSlider.setProgress(prefs.getInt("bg_opacity", 75));
        bgSlider.setOnSeekBarChangeListener(new BgSeek(this));
        bgBox.addView(bgSlider);
        p.addView(bgBox);
        p.addView(divider());

        TextView clearBtn = new TextView(this);
        clearBtn.setText("Clear all projects");
        clearBtn.setTextSize(14);
        clearBtn.setTextColor(0xFFBA3A34);
        clearBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        clearBtn.setBackground(boxBg(0xFFF2F1ED, 0xFFC8A5A2, 1, 2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        clearBtn.setLayoutParams(lp);
        clearBtn.setOnClickListener(v -> {
            tapSound();
            File dir = new File(getFilesDir(), "projects");
            if (dir.exists() && dir.listFiles() != null) {
                for (File f : dir.listFiles()) deleteRecursive(f);
            }
            clearBtn.setText("All projects cleared");
        });
        p.addView(clearBtn);
        sv.addView(p);
        return sv;
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory() && f.listFiles() != null) {
            for (File c : f.listFiles()) deleteRecursive(c);
        }
        f.delete();
    }

    private LinearLayout prefGroup(String title, String key, String[] opts, String def) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(14), 0, dp(14));
        TextView lbl = new TextView(this);
        lbl.setText(title);
        lbl.setTextSize(11);
        lbl.setTextColor(0xFF6E6D68);
        lbl.setPadding(0, 0, 0, dp(8));
        box.addView(lbl);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String cur = prefs.getString(key, def);
        List<TextView> btns = new ArrayList<>();
        for (String o : opts) {
            TextView b = new TextView(this);
            b.setText(o);
            b.setTextSize(13);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(4), dp(9), dp(4), dp(9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, dp(6), 0);
            b.setLayoutParams(lp);
            styleOpt(b, o.equals(cur));
            b.setOnClickListener(v -> {
                tapSound();
                SharedPreferences.Editor ed = prefs.edit().putString(key, o);
                if ("soundlabel".equals(key)) ed.putBoolean("sound", "On".equals(o));
                ed.apply();
                for (TextView other : btns) styleOpt(other, other == b);
            });
            btns.add(b);
            row.addView(b);
        }
        box.addView(row);
        return box;
    }

    private void styleOpt(TextView b, boolean sel) {
        b.setTextColor(sel ? 0xFF285884 : 0xFF3A3A3C);
        b.setBackground(boxBg(sel ? 0xFFDCE7F2 : 0xFFF2F1ED, sel ? 0xFF285884 : 0xFFCECDC8, 1, 2));
    }

    private View buildNotes() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(22), dp(28), dp(22), dp(22));
        p.addView(screenHeader("My notes"));
        p.addView(divider());

        ScrollView sv = new ScrollView(this);
        sv.setPadding(0, dp(14), 0, 0);
        notesList = new LinearLayout(this);
        notesList.setOrientation(LinearLayout.VERTICAL);
        sv.addView(notesList);
        p.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return p;
    }

    private void updateHistoryButtons(boolean canUndo, boolean canRedo) {
        if (undoBtn != null) {
            undoBtn.setEnabled(canUndo);
            undoBtn.setTextColor(canUndo ? 0xFF285884 : 0xFFB0AFA9);
        }
        if (redoBtn != null) {
            redoBtn.setEnabled(canRedo);
            redoBtn.setTextColor(canRedo ? 0xFF285884 : 0xFFB0AFA9);
        }
    }

    private View buildEditor() {
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setId(9001); top.setBackgroundColor(0xFFE9E8E4);
        top.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView back = new TextView(this);
        back.setText("\u2190");
        back.setTextColor(0xFF285884);
        back.setTextSize(24);
        back.setPadding(0, 0, dp(10), 0);
        back.setOnClickListener(v -> { tapSound(); showScreen(homeScreen); });
        top.addView(back);

        saveBtn = new TextView(this);
        saveBtn.setText("Save");
        saveBtn.setTextColor(0xFF285884);
        saveBtn.setTextSize(15);
        saveBtn.setPaintFlags(saveBtn.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        saveBtn.setOnClickListener(v -> { tapSound(); saveProject(); });
        top.addView(saveBtn);

        titleInput = new EditText(this);
        titleInput.setText("Untitled");
        titleInput.setTextColor(0xFF3A3A3C);
        titleInput.setTextSize(15);
        titleInput.setGravity(Gravity.CENTER);
        titleInput.setBackground(null);
        titleInput.setSingleLine(true);
        top.addView(titleInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        undoBtn = new TextView(this);
        undoBtn.setText("\u21A9");
        undoBtn.setTextSize(19);
        undoBtn.setPadding(dp(6), dp(2), dp(6), dp(2));
        undoBtn.setOnClickListener(v -> { tapSound(); canvasView.undo(); });
        top.addView(undoBtn);

        redoBtn = new TextView(this);
        redoBtn.setText("\u21AA");
        redoBtn.setTextSize(19);
        redoBtn.setPadding(dp(6), dp(2), dp(10), dp(2));
        redoBtn.setOnClickListener(v -> { tapSound(); canvasView.redo(); });
        top.addView(redoBtn);
        updateHistoryButtons(false, false);

        zoomLabel = new TextView(this);
        zoomLabel.setText("100%");
        zoomLabel.setTextColor(0xFF6E6D68);
        zoomLabel.setTextSize(13);
        zoomLabel.setCompoundDrawables(new ZoomIconDrawable(dp(13), 0xFF6E6D68), null, null, null);
        zoomLabel.setCompoundDrawablePadding(dp(4));
        top.addView(zoomLabel);

        col.addView(top);
        col.addView(divider());

        canvasView = new InkCanvasView(this);
        canvasView.onTextEditRequest = () -> editActiveTextDialog();
        canvasView.listener = new CanvasListener(this);
        col.addView(canvasView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(divider());

        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL);
        bot.setGravity(Gravity.CENTER_VERTICAL);
        bot.setId(9002); bot.setBackgroundColor(0xFFE9E8E4);
        bot.setPadding(dp(12), dp(8), dp(12), dp(8));

        btnBrush = roundToolBtn("\u270E", true, v -> {
            tapSound();
            if (!"brush".equals(canvasView.tool)) selectTool("brush");
            else togglePopup(brushPopup);
        });
        bot.addView(btnBrush);

        btnEraser = roundToolBtn("\u232B", false, v -> { tapSound(); selectTool("eraser"); });
        bot.addView(btnEraser);

        FrameLayout colorWrap = new FrameLayout(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(38), dp(38));
        clp.setMargins(0, 0, dp(8), 0);
        colorWrap.setLayoutParams(clp);
        colorWrap.setBackground(boxBg(0xFFF2F1ED, 0xFFC8C7C2, 1, 19));
        colorDot = new View(this);
        colorDot.setBackground(boxBg(0xFF1C1C1E, 0x33000000, 1, 9));
        colorWrap.addView(colorDot, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        colorWrap.setOnClickListener(v -> { tapSound(); togglePopup(colorPopup); });
        btnColor = colorWrap;
        bot.addView(btnColor);

        sizeSlider = new SeekBar(this);
        sizeSlider.setMax(34);
        sizeSlider.setProgress(5);
        sizeSlider.setOnSeekBarChangeListener(new SizeSeek(this));
        bot.addView(sizeSlider, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnText = roundToolBtn("T", false, v -> {
            tapSound();
            if (!"text".equals(canvasView.tool)) {
                selectTool("text");
                if (canvasView.layers.get(canvasView.activeLayer).texts.isEmpty()) canvasView.addTextNote();
            } else togglePopup(textPopup);
        });
        bot.addView(btnText);

        btnLayers = roundToolBtn("\u2630", false, v -> {
            tapSound();
            if ("text".equals(canvasView.tool)) selectTool("brush");
            refreshLayersList();
            togglePopup(layersPopup);
        });
        bot.addView(btnLayers);

        col.addView(bot);
        wrap.addView(col);
        buildPopups(wrap);
        return wrap;
    }

    private TextView roundToolBtn(String txt, boolean active, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(txt);
        b.setTextSize(16);
        b.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.setMargins(0, 0, dp(8), 0);
        b.setLayoutParams(lp);
        styleToolBtn(b, active);
        b.setOnClickListener(click);
        return b;
    }

    private void styleToolBtn(View v, boolean active) {
        v.setBackground(boxBg(active ? 0xFFDCE7F2 : 0xFFF2F1ED, active ? 0xFF285884 : 0xFFC8C7C2, 1, 19));
        if (v instanceof TextView) ((TextView) v).setTextColor(active ? 0xFF285884 : 0xFF3A3A3C);
    }

    private void selectTool(String t) {
        closePopups();
        canvasView.tool = t;
        canvasView.invalidate();
        styleToolBtn(btnBrush, "brush".equals(t));
        styleToolBtn(btnEraser, "eraser".equals(t));
        styleToolBtn(btnText, "text".equals(t));
        sizeSlider.setProgress((int) ("eraser".equals(t) ? canvasView.eraserSize : canvasView.brushSize) - 1);
    }

    private void closePopups() {
        if (brushPopup != null) brushPopup.setVisibility(View.GONE);
        if (colorPopup != null) colorPopup.setVisibility(View.GONE);
        if (textPopup != null) textPopup.setVisibility(View.GONE);
        if (layersPopup != null) layersPopup.setVisibility(View.GONE);
    }

    private void togglePopup(View target) {
        boolean vis = target.getVisibility() == View.VISIBLE;
        closePopups();
        if (!vis) target.setVisibility(View.VISIBLE);
    }

    private LinearLayout makePopup(int gravity, int widthDp) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(boxBg(0xFFF2F1ED, 0xFF1C1C1E, 2, 2));
        p.setPadding(dp(10), dp(10), dp(10), dp(10));
        p.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            widthDp > 0 ? dp(widthDp) : ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            gravity | Gravity.BOTTOM
        );
        lp.setMargins(dp(16), 0, dp(16), dp(62));
        p.setLayoutParams(lp);
        return p;
    }

    private void openEditor(String projId) {
        showScreen(editorScreen);
        canvasView.layers.clear();
        canvasView.activeText = null;
        canvasView.brushType = prefs.getString("brush", "Pen");
        String sz = prefs.getString("sizelabel", "Medium");
        canvasView.brushSize = "Thin".equals(sz) ? 3f : ("Bold".equals(sz) ? 12f : 6f);
        if (projId == null) {
            currentProjectId = String.valueOf(System.currentTimeMillis());
            titleInput.setText("Untitled");
            canvasView.addLayer();
        } else {
            currentProjectId = projId;
            loadProject(projId);
        }
        canvasView.notifyHistory();
        selectTool("brush");
    }

    private void saveProject() {
        try {
            File dir = new File(getFilesDir(), "projects/" + currentProjectId);
            dir.mkdirs();
            JSONObject meta = new JSONObject();
            meta.put("title", titleInput.getText().toString().trim());
            JSONArray arr = new JSONArray();
            for (int i = 0; i < canvasView.layers.size(); i++) {
                InkCanvasView.Layer l = canvasView.layers.get(i);
                FileOutputStream fos = new FileOutputStream(new File(dir, "layer_" + i + ".png"));
                l.bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                fos.close();
                JSONObject lo = new JSONObject();
                lo.put("name", l.name); lo.put("visible", l.visible);
                JSONArray ta = new JSONArray();
                for (InkCanvasView.TextNote tn : l.texts) {
                    JSONObject to = new JSONObject();
                    to.put("text", tn.text); to.put("x", tn.x); to.put("y", tn.y);
                    to.put("size", tn.size); to.put("angle", tn.angle);
                    to.put("color", tn.color); to.put("font", tn.font);
                    ta.put(to);
                }
                lo.put("texts", ta); arr.put(lo);
            }
            meta.put("layers", arr);
            FileWriter fw = new FileWriter(new File(dir, "meta.json"));
            fw.write(meta.toString()); fw.close();
            saveBtn.setText("Saved");
            saveBtn.postDelayed(() -> saveBtn.setText("Save"), 900);
        } catch (Exception ignored) {}
    }

    private void loadProject(String id) {
        try {
            File dir = new File(getFilesDir(), "projects/" + id);
            BufferedReader br = new BufferedReader(new FileReader(new File(dir, "meta.json")));
            JSONObject meta = new JSONObject(br.readLine());
            br.close();
            titleInput.setText(meta.optString("title", "Untitled"));
            JSONArray arr = meta.getJSONArray("layers");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject lo = arr.getJSONObject(i);
                canvasView.addLayer();
                InkCanvasView.Layer l = canvasView.layers.get(i);
                l.name = lo.optString("name", "Layer " + (i + 1));
                l.visible = lo.optBoolean("visible", true);
                Bitmap bmp = BitmapFactory.decodeFile(new File(dir, "layer_" + i + ".png").getAbsolutePath());
                if (bmp != null) l.canvas.drawBitmap(bmp, 0, 0, null);
                JSONArray ta = lo.getJSONArray("texts");
                for (int j = 0; j < ta.length(); j++) {
                    JSONObject to = ta.getJSONObject(j);
                    InkCanvasView.TextNote tn = new InkCanvasView.TextNote();
                    tn.text = to.getString("text"); tn.x = (float) to.getDouble("x"); tn.y = (float) to.getDouble("y");
                    tn.size = (float) to.getDouble("size"); tn.angle = (float) to.getDouble("angle");
                    tn.color = to.getInt("color"); tn.font = to.getString("font");
                    l.texts.add(tn);
                }
            }
            canvasView.invalidate();
        } catch (Exception ignored) {}
    }

    private void openNotes() {
        showScreen(notesScreen);
        notesList.removeAllViews();
        File rootDir = new File(getFilesDir(), "projects");
        File[] dirs = rootDir.exists() ? rootDir.listFiles() : null;
        if (dirs == null || dirs.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("No saved projects yet.");
            empty.setTextColor(0xFF6E6D68);
            notesList.addView(empty);
            return;
        }
        Arrays.sort(dirs, (a, b) -> b.getName().compareTo(a.getName()));
        for (File d : dirs) {
            try {
                BufferedReader br = new BufferedReader(new FileReader(new File(d, "meta.json")));
                JSONObject meta = new JSONObject(br.readLine());
                br.close();
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(16), dp(16), dp(16), dp(16));
                card.setBackground(boxBg(0xFFF2F1ED, 0xFFCECDC8, 1, 2));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, 0, dp(10));
                card.setLayoutParams(clp);
                TextView t = new TextView(this);
                t.setText(meta.optString("title", "Untitled"));
                t.setTextSize(17); t.setTextColor(0xFF3A3A3C);
                card.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                final String pid = d.getName();
                card.setOnClickListener(v -> { tapSound(); openEditor(pid); });
                TextView del = new TextView(this);
                del.setText("\u2715"); del.setTextSize(15); del.setTextColor(0xFFBA3A34);
                del.setPadding(dp(10), dp(4), dp(4), dp(4));
                del.setOnClickListener(v -> { tapSound(); deleteRecursive(d); openNotes(); });
                card.addView(del);
                notesList.addView(card);
            } catch (Exception ignored) {}
    }
 }
    private void refreshLayersList() {
        layersList.removeAllViews();
        for (int i = canvasView.layers.size() - 1; i >= 0; i--) {
            final int idx = i;
            InkCanvasView.Layer l = canvasView.layers.get(i);
            boolean sel = idx == canvasView.activeLayer;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(6), dp(8), dp(6));
            row.setBackground(boxBg(sel ? 0xFFDCE7F2 : 0xFFF2F1ED, sel ? 0xFF285884 : 0xFFCECDC8, 1, 2));
            row.setOnClickListener(v -> { tapSound(); canvasView.activeLayer = idx; canvasView.notifyHistory(); refreshLayersList(); });

            TextView nm = new TextView(this);
            nm.setText(l.name);
            nm.setTextSize(13);
            nm.setTextColor(sel ? 0xFF285884 : 0xFF3A3A3C);
            row.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.addView(miniBtn("\u2191", v -> {
                if (idx < canvasView.layers.size() - 1) {
                    Collections.swap(canvasView.layers, idx, idx + 1);
                    canvasView.activeLayer = idx + 1;
                    canvasView.invalidate(); refreshLayersList();
                }
            }));
            row.addView(miniBtn("\u2193", v -> {
                if (idx > 0) {
                    Collections.swap(canvasView.layers, idx, idx - 1);
                    canvasView.activeLayer = idx - 1;
                    canvasView.invalidate(); refreshLayersList();
                }
            }));
            row.addView(miniBtn(l.visible ? "Hide" : "Show", v -> {
                l.visible = !l.visible; canvasView.invalidate(); refreshLayersList();
            }));
            if (canvasView.layers.size() > 1) {
                row.addView(miniBtn("\u2715", v -> {
                    canvasView.layers.remove(idx);
                    canvasView.activeLayer = Math.max(0, canvasView.layers.size() - 1);
                    canvasView.notifyHistory();
                    canvasView.invalidate(); refreshLayersList();
                }));
            }
            layersList.addView(row);
        }
    }

    private TextView miniBtn(String t, View.OnClickListener c) {
        TextView b = new TextView(this);
        b.setText(t); b.setTextSize(11); b.setTextColor(0xFF3A3A3C);
        b.setPadding(dp(6), dp(3), dp(6), dp(3));
        b.setOnClickListener(v -> { tapSound(); c.onClick(v); });
        return b;
    }

    static class SVView extends View {
        MainActivity a; float[] hsv; Runnable apply;
        SVView(MainActivity a, float[] hsv, Runnable apply) { super(a); this.a = a; this.hsv = hsv; this.apply = apply; }
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            int hueCol = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
            Paint p1 = new Paint(); p1.setShader(new LinearGradient(0, 0, w, 0, Color.WHITE, hueCol, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p1);
            Paint p2 = new Paint(); p2.setShader(new LinearGradient(0, 0, 0, h, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p2);
            Paint th = new Paint(Paint.ANTI_ALIAS_FLAG); th.setStyle(Paint.Style.STROKE); th.setStrokeWidth(a.dp(2)); th.setColor(Color.WHITE);
            c.drawCircle(hsv[1] * w, (1f - hsv[2]) * h, a.dp(6), th);
        }
    }

    static class HueView extends View {
        MainActivity a; float[] hsv; Runnable apply;
        HueView(MainActivity a, float[] hsv, Runnable apply) { super(a); this.a = a; this.hsv = hsv; this.apply = apply; }
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            int[] cols = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
            Paint p = new Paint(); p.setShader(new LinearGradient(0, 0, w, 0, cols, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            Paint th = new Paint(Paint.ANTI_ALIAS_FLAG); th.setColor(Color.WHITE);
            c.drawRect(hsv[0] / 360f * w - a.dp(3), 0, hsv[0] / 360f * w + a.dp(3), h, th);
        }
    }

    static class HexWatcher implements TextWatcher {
        MainActivity a; float[] hsv; View dot;
        HexWatcher(MainActivity a, float[] hsv, View dot) { this.a = a; this.hsv = hsv; this.dot = dot; }
        public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
        public void onTextChanged(CharSequence s, int st, int b, int c) {}
        public void afterTextChanged(Editable s) {
            String t = s.toString().trim();
            if (!t.startsWith("#")) t = "#" + t;
            if (t.matches("^#[0-9A-Fa-f]{6}$")) {
                int col = Color.parseColor(t);
                Color.colorToHSV(col, hsv);
                a.canvasView.currentColor = col;
                dot.setBackground(a.boxBg(col, 0x33000000, 1, 9));
                if ("text".equals(a.canvasView.tool) && a.canvasView.activeText != null) {
                    a.canvasView.activeText.color = col; a.canvasView.invalidate();
                }
            }
        }
    }

    static class TSizeListener implements SeekBar.OnSeekBarChangeListener {
        MainActivity a;
        TSizeListener(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int p, boolean u) {
            if (a.canvasView.activeText != null) { a.canvasView.activeText.size = 10 + p; a.canvasView.invalidate(); }
        }
        public void onStartTrackingTouch(SeekBar s) { if (a.canvasView.activeText != null) a.canvasView.saveUndoState(); }
        public void onStopTrackingTouch(SeekBar s) {}
    }

    static class TRotListener implements SeekBar.OnSeekBarChangeListener {
        MainActivity a;
        TRotListener(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int p, boolean u) {
            if (a.canvasView.activeText != null) { a.canvasView.activeText.angle = p - 180; a.canvasView.invalidate(); }
        }
        public void onStartTrackingTouch(SeekBar s) { if (a.canvasView.activeText != null) a.canvasView.saveUndoState(); }
        public void onStopTrackingTouch(SeekBar s) {}
    }

    static class ZoomIconDrawable extends android.graphics.drawable.Drawable {
        int size, color;
        ZoomIconDrawable(int size, int color) { this.size = size; this.color = color; setBounds(0, 0, size, size); }
        public void draw(Canvas c) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setColor(color);
            p.setStrokeWidth(size * 0.13f); p.setStrokeCap(Paint.Cap.ROUND);
            float r = size * 0.30f, cx = size * 0.42f, cy = size * 0.42f;
            c.drawCircle(cx, cy, r, p);
            c.drawLine(cx + r * 0.72f, cy + r * 0.72f, size * 0.88f, size * 0.88f, p);
        }
        public void setAlpha(int a) {}
        public void setColorFilter(ColorFilter cf) {}
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private void editActiveTextDialog() {
        if (canvasView.activeText == null) return;
        EditText et = new EditText(this);
        if (!"Write here...".equals(canvasView.activeText.text)) et.setText(canvasView.activeText.text);
        new AlertDialog.Builder(this).setTitle("Text").setView(et)
            .setPositiveButton("OK", (d, w) -> {
                canvasView.saveUndoState();
                String val = et.getText().toString().trim();
                canvasView.activeText.text = val.isEmpty() ? "Write here..." : val;
                canvasView.invalidate();
            })
            .setNegativeButton("Delete", (d, w) -> {
                canvasView.saveUndoState();
                canvasView.layers.get(canvasView.activeLayer).texts.remove(canvasView.activeText);
                canvasView.activeText = null;
                canvasView.invalidate();
            }).show();
    }

    private void buildPopups(FrameLayout wrap) {
        brushPopup = makePopup(Gravity.START, 150);
        String[] brushes = {"Pen", "Highlighter", "Airbrush", "Brush"};
        List<TextView> bOpts = new ArrayList<>();
        for (String br : brushes) {
            TextView o = new TextView(this);
            o.setText(br);
            o.setTextSize(14);
            o.setPadding(dp(12), dp(8), dp(12), dp(8));
            styleOpt(o, br.equals(canvasView.brushType));
            o.setOnClickListener(v -> {
                tapSound();
                canvasView.brushType = br;
                for (TextView x : bOpts) styleOpt(x, x == o);
                selectTool("brush");
            });
            bOpts.add(o);
            brushPopup.addView(o);
        }
        wrap.addView(brushPopup);

        colorPopup = makePopup(Gravity.START, 240);
        final float[] hsv = new float[]{0f, 0f, 0.11f};
        EditText hexEt = new EditText(this);
        hexEt.setText("#1C1C1E");
        hexEt.setTextSize(14);
        hexEt.setTypeface(Typeface.MONOSPACE);
        hexEt.setSingleLine(true);

        View svView = new SVView(this, hsv, null);
        svView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)));

        View hueView = new HueView(this, hsv, null);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18));
        hlp.setMargins(0, dp(8), 0, dp(8));
        hueView.setLayoutParams(hlp);

        Runnable applyColor = () -> {
            int col = Color.HSVToColor(hsv);
            canvasView.currentColor = col;
            colorDot.setBackground(boxBg(col, 0x33000000, 1, 9));
            hexEt.setText(String.format("#%06X", (0xFFFFFF & col)));
            if ("text".equals(canvasView.tool) && canvasView.activeText != null) {
                canvasView.activeText.color = col;
                canvasView.invalidate();
            }
            svView.invalidate();
            hueView.invalidate();
        };

        svView.setOnTouchListener((v, e) -> {
            hsv[1] = Math.max(0f, Math.min(1f, e.getX() / v.getWidth()));
            hsv[2] = 1f - Math.max(0f, Math.min(1f, e.getY() / v.getHeight()));
            applyColor.run();
            return true;
        });
        hueView.setOnTouchListener((v, e) -> {
            hsv[0] = Math.max(0f, Math.min(360f, e.getX() / v.getWidth() * 360f));
            applyColor.run();
            return true;
        });
        hexEt.addTextChangedListener(new HexWatcher(this, hsv, colorDot));
        colorPopup.addView(svView);
        colorPopup.addView(hueView);
        colorPopup.addView(hexEt);
        wrap.addView(colorPopup);

        textPopup = makePopup(Gravity.END, 215);
        TextView addTxtBtn = new TextView(this);
        addTxtBtn.setText("+ Add text box");
        addTxtBtn.setTextColor(Color.WHITE);
        addTxtBtn.setBackgroundColor(0xFF285884);
        addTxtBtn.setGravity(Gravity.CENTER);
        addTxtBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        addTxtBtn.setOnClickListener(v -> { tapSound(); textPopup.setVisibility(View.GONE); canvasView.addTextNote(); editActiveTextDialog(); });
        textPopup.addView(addTxtBtn);

        TextView editTxtBtn = new TextView(this);
        editTxtBtn.setText("Edit text content");
        editTxtBtn.setTextColor(0xFF285884);
        editTxtBtn.setGravity(Gravity.CENTER);
        editTxtBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        editTxtBtn.setOnClickListener(v -> { tapSound(); textPopup.setVisibility(View.GONE); editActiveTextDialog(); });
        textPopup.addView(editTxtBtn);

        SeekBar tSize = new SeekBar(this);
        tSize.setMax(40); tSize.setProgress(14);
        tSize.setOnSeekBarChangeListener(new TSizeListener(this));
        textPopup.addView(tSize);

        SeekBar tRot = new SeekBar(this);
        tRot.setMax(360); tRot.setProgress(180);
        tRot.setOnSeekBarChangeListener(new TRotListener(this));
        textPopup.addView(tRot);

        for (String fn : new String[]{"sans", "serif", "mono", "cursive"}) {
            TextView fo = new TextView(this);
            fo.setText(fn);
            fo.setPadding(dp(10), dp(6), dp(10), dp(6));
            fo.setOnClickListener(v -> {
                tapSound();
                if (canvasView.activeText != null) {
                    canvasView.saveUndoState();
                    canvasView.activeText.font = fn;
                    canvasView.invalidate();
                }
            });
            textPopup.addView(fo);
        }
        wrap.addView(textPopup);

        layersPopup = makePopup(Gravity.END, 225);
        LinearLayout lHead = new LinearLayout(this);
        lHead.setOrientation(LinearLayout.HORIZONTAL);
        lHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView lTitle = new TextView(this);
        lTitle.setText("LAYERS");
        lTitle.setTextSize(11);
        lTitle.setTextColor(0xFF6E6D68);
        lHead.addView(lTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView lNew = new TextView(this);
        lNew.setText("+ New");
        lNew.setTextColor(Color.WHITE);
        lNew.setBackgroundColor(0xFF285884);
        lNew.setPadding(dp(8), dp(4), dp(8), dp(4));
        lNew.setOnClickListener(v -> { tapSound(); canvasView.addLayer(); refreshLayersList(); });
        lHead.addView(lNew);
        layersPopup.addView(lHead);

        layersList = new LinearLayout(this);
        layersList.setOrientation(LinearLayout.VERTICAL);
        layersList.setPadding(0, dp(8), 0, 0);
        layersPopup.addView(layersList);
        wrap.addView(layersPopup);
    }
    static class BgSeek implements SeekBar.OnSeekBarChangeListener {
        MainActivity a; BgSeek(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int p, boolean u) { a.prefs.edit().putInt("bg_opacity", p).apply(); a.applyCustomBackground(); }
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) {}
    }
    static class SizeSeek implements SeekBar.OnSeekBarChangeListener {
        MainActivity a; SizeSeek(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int p, boolean u) {
            int val = Math.max(1, p + 1);
            if ("eraser".equals(a.canvasView.tool)) a.canvasView.eraserSize = val; else a.canvasView.brushSize = val;
        }
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) {}
    }
    static class CanvasListener implements InkCanvasView.OnViewChanged {
        MainActivity a; CanvasListener(MainActivity a) { this.a = a; }
        public void onZoom(int pct) { a.zoomLabel.setText(pct + "%"); }
        public void onHistoryChanged(boolean canUndo, boolean canRedo) { a.updateHistoryButtons(canUndo, canRedo); }
    }
}
