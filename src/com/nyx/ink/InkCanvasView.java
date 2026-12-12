package com.nyx.ink;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

public class InkCanvasView extends View {
    public static class TextNote {
        public String text = "Write here...";
        public float x = 40f, y = 60f, size = 24f, angle = 0f;
        public int color = 0xFF1C1C1E;
        public String font = "sans";

        public TextNote copy() {
            TextNote c = new TextNote();
            c.text = text; c.x = x; c.y = y;
            c.size = size; c.angle = angle;
            c.color = color; c.font = font;
            return c;
        }
    }

    public static class HistoryState {
        public Bitmap bitmap;
        public List<TextNote> texts;

        public HistoryState(Bitmap bmp, List<TextNote> srcTexts) {
            this.bitmap = bmp.copy(Bitmap.Config.ARGB_8888, true);
            this.texts = new ArrayList<>();
            for (TextNote t : srcTexts) this.texts.add(t.copy());
        }
    }

    public static class Layer {
        public String name;
        public boolean visible = true;
        public Bitmap bitmap;
        public Canvas canvas;
        public List<TextNote> texts = new ArrayList<>();
        public Deque<HistoryState> undoStack = new ArrayDeque<>();
        public Deque<HistoryState> redoStack = new ArrayDeque<>();

        public Layer(String name, int w, int h) {
            this.name = name;
            this.bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            this.canvas = new Canvas(this.bitmap);
        }
    }

    public interface OnViewChanged {
        void onZoom(int pct);
        void onHistoryChanged(boolean canUndo, boolean canRedo);
    }
    public OnViewChanged listener;
    public Runnable onTextEditRequest;

    public final int sheetW = 840, sheetH = 1188;
    public final List<Layer> layers = new ArrayList<>();
    public int activeLayer = 0;
    public TextNote activeText = null;

    public String tool = "brush";
    public String brushType = "Pen";
    public int currentColor = 0xFF1C1C1E;
    public float brushSize = 6f, eraserSize = 28f;

    private float scale = 1f, panX = 0f, panY = 0f;
    private float startDist = 0f, startScale = 1f, lastMidX = 0f, lastMidY = 0f;
    private boolean isPinching = false, isDrawing = false, isDraggingText = false;
    private boolean textMoved = false, textWasAlreadyActive = false;
    private float lastX = 0f, lastY = 0f, dragStartX = 0f, dragStartY = 0f, textStartX = 0f, textStartY = 0f;

    private final Paint sheetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();

    public InkCanvasView(Context ctx) {
        super(ctx);
        sheetPaint.setColor(0xFFF7F6F2);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(0xFFC6C5C0);
        borderPaint.setStrokeWidth(2f);
        drawPaint.setStrokeCap(Paint.Cap.ROUND);
        drawPaint.setStrokeJoin(Paint.Join.ROUND);
        addLayer();
    }

    public void notifyHistory() {
        if (listener != null) listener.onHistoryChanged(canUndo(), canRedo());
    }

    public void saveUndoState() {
        if (layers.isEmpty()) return;
        Layer l = layers.get(activeLayer);
        if (l.undoStack.size() >= 15) {
            HistoryState oldest = l.undoStack.removeFirst();
            if (oldest.bitmap != null && !oldest.bitmap.isRecycled()) oldest.bitmap.recycle();
        }
        l.undoStack.addLast(new HistoryState(l.bitmap, l.texts));
        for (HistoryState r : l.redoStack) {
            if (r.bitmap != null && !r.bitmap.isRecycled()) r.bitmap.recycle();
        }
        l.redoStack.clear();
        notifyHistory();
    }

    public boolean canUndo() {
        return !layers.isEmpty() && !layers.get(activeLayer).undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !layers.isEmpty() && !layers.get(activeLayer).redoStack.isEmpty();
    }

    public void undo() {
        if (!canUndo()) return;
        Layer l = layers.get(activeLayer);
        l.redoStack.addLast(new HistoryState(l.bitmap, l.texts));
        restoreState(l, l.undoStack.removeLast());
        notifyHistory();
        invalidate();
    }

    public void redo() {
        if (!canRedo()) return;
        Layer l = layers.get(activeLayer);
        l.undoStack.addLast(new HistoryState(l.bitmap, l.texts));
        restoreState(l, l.redoStack.removeLast());
        notifyHistory();
        invalidate();
    }

    private void restoreState(Layer l, HistoryState state) {
        l.bitmap.eraseColor(Color.TRANSPARENT);
        l.canvas.drawBitmap(state.bitmap, 0, 0, null);
        if (state.bitmap != null && !state.bitmap.isRecycled()) state.bitmap.recycle();
        l.texts.clear();
        for (TextNote t : state.texts) l.texts.add(t.copy());
        activeText = l.texts.isEmpty() ? null : l.texts.get(l.texts.size() - 1);
    }

    public void addLayer() {
        if (layers.size() >= 6) return;
        layers.add(new Layer("Layer " + (layers.size() + 1), sheetW, sheetH));
        activeLayer = layers.size() - 1;
        notifyHistory();
        invalidate();
    }

    public void addTextNote() {
        if (layers.isEmpty()) addLayer();
        saveUndoState();
        TextNote tn = new TextNote();
        tn.color = currentColor;
        tn.y = 80f + layers.get(activeLayer).texts.size() * 65f;
        layers.get(activeLayer).texts.add(tn);
        activeText = tn;
        tool = "text";
        invalidate();
    }

    private float baseFitScale() {
        if (getWidth() == 0 || getHeight() == 0) return 1f;
        return Math.min((getWidth() * 0.84f) / sheetW, (getHeight() * 0.84f) / sheetH);
    }

    private float[] toSheetCoords(float vx, float vy) {
        float s = baseFitScale() * scale;
        float cx = getWidth() / 2f + panX;
        float cy = getHeight() / 2f + panY;
        return new float[]{(vx - cx) / s + sheetW / 2f, (vy - cy) / s + sheetH / 2f};
    }

    private float rubber(float v, float min, float max) {
        if (v < min) return min - (min - v) * 0.25f;
        if (v > max) return max + (v - max) * 0.25f;
        return v;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // show root bg
        float s = baseFitScale() * scale;
        canvas.save();
        canvas.translate(getWidth() / 2f + panX, getHeight() / 2f + panY);
        canvas.scale(s, s);
        canvas.translate(-sheetW / 2f, -sheetH / 2f);
        canvas.drawRect(0, 0, sheetW, sheetH, sheetPaint);
        canvas.drawRect(0, 0, sheetW, sheetH, borderPaint);
        for (Layer l : layers) {
            if (!l.visible) continue;
            canvas.drawBitmap(l.bitmap, 0, 0, null);
            for (TextNote tn : l.texts) {
                canvas.save();
                canvas.translate(tn.x, tn.y);
                canvas.rotate(tn.angle);
                textPaint.setColor(tn.color);
                textPaint.setTextSize(tn.size * 2f);
                textPaint.setTypeface(getTypeface(tn.font));
                canvas.drawText(tn.text, 0, tn.size * 2f, textPaint);
                if ("text".equals(tool) && tn == activeText) {
                    Paint boxP = new Paint(Paint.ANTI_ALIAS_FLAG);
                    boxP.setStyle(Paint.Style.STROKE);
                    boxP.setColor(0xFF285884);
                    boxP.setStrokeWidth(2.5f);
                    float w = Math.max(140f, textPaint.measureText(tn.text) + 24f);
                    canvas.drawRect(-8f, 0f, w, tn.size * 2.4f, boxP);
                }
                canvas.restore();
            }
        }
        canvas.restore();
    }

    private Typeface getTypeface(String f) {
        if ("serif".equals(f)) return Typeface.SERIF;
        if ("mono".equals(f)) return Typeface.MONOSPACE;
        if ("cursive".equals(f)) return Typeface.create("cursive", Typeface.ITALIC);
        return Typeface.SANS_SERIF;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (e.getPointerCount() >= 2) {
            isDrawing = false;
            isDraggingText = false;
            float dx = e.getX(1) - e.getX(0);
            float dy = e.getY(1) - e.getY(0);
            float dist = Math.max(30f, (float) Math.hypot(dx, dy));
            float midX = (e.getX(0) + e.getX(1)) / 2f;
            float midY = (e.getY(0) + e.getY(1)) / 2f;
            if (!isPinching || action == MotionEvent.ACTION_POINTER_DOWN) {
                isPinching = true;
                startDist = dist; startScale = scale;
                lastMidX = midX; lastMidY = midY;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float rawScale = startScale * ((dist - startDist) / 420f + 1f);
                scale = Math.min(2.4f, Math.max(0.85f, rubber(rawScale, 0.9f, 2.2f)));
                float maxPan = Math.max(0f, (scale - 1f) * 280f);
                panX = rubber(panX + (midX - lastMidX) * 0.75f, -maxPan, maxPan);
                panY = rubber(panY + (midY - lastMidY) * 0.75f, -maxPan * 1.4f, maxPan * 1.4f);
                lastMidX = midX; lastMidY = midY;
                if (listener != null) listener.onZoom(Math.round(scale * 100));
                invalidate();
            }
            return true;
        }
        if (isPinching) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isPinching = false;
                springBack();
            }
            return true;
        }
        if (layers.isEmpty()) return true;
        Layer l = layers.get(activeLayer);
        float[] pt = toSheetCoords(e.getX(), e.getY());
        float sx = pt[0], sy = pt[1];
        if ("text".equals(tool)) {
            if (action == MotionEvent.ACTION_DOWN) {
                for (int i = l.texts.size() - 1; i >= 0; i--) {
                    TextNote tn = l.texts.get(i);
                    textPaint.setTextSize(tn.size * 2f);
                    textPaint.setTypeface(getTypeface(tn.font));
                    float hitW = Math.max(160f, textPaint.measureText(tn.text) + 40f);
                    if (sx >= tn.x - 30 && sx <= tn.x + hitW && sy >= tn.y - 20 && sy <= tn.y + tn.size * 3f) {
                        textWasAlreadyActive = (activeText == tn);
                        activeText = tn;
                        isDraggingText = true;
                        textMoved = false;
                        dragStartX = sx; dragStartY = sy;
                        textStartX = tn.x; textStartY = tn.y;
                        invalidate();
                        return true;
                    }
                }
            } else if (action == MotionEvent.ACTION_MOVE && isDraggingText && activeText != null) {
                float dx = sx - dragStartX, dy = sy - dragStartY;
                if (!textMoved && Math.hypot(dx, dy) > 8f) {
                    saveUndoState();
                    textMoved = true;
                }
                if (textMoved) {
                    activeText.x = Math.max(0, Math.min(sheetW - 80, textStartX + dx));
                    activeText.y = Math.max(0, Math.min(sheetH - 40, textStartY + dy));
                    invalidate();
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (isDraggingText && !textMoved && textWasAlreadyActive && onTextEditRequest != null) {
                    isDraggingText = false;
                    onTextEditRequest.run();
                    return true;
                }
                isDraggingText = false;
            }
            return true;
        }

        if (!l.visible) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            saveUndoState();
            isDrawing = true;
            lastX = sx; lastY = sy;
            applyStroke(l.canvas, sx, sy, sx + 0.1f, sy + 0.1f);
            invalidate();
        } else if (action == MotionEvent.ACTION_MOVE && isDrawing) {
            applyStroke(l.canvas, lastX, lastY, sx, sy);
            lastX = sx; lastY = sy;
            invalidate();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            isDrawing = false;
        }
        return true;
    }

    private void applyStroke(Canvas c, float x1, float y1, float x2, float y2) {
        if ("eraser".equals(tool)) {
            drawPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            drawPaint.setStyle(Paint.Style.STROKE);
            drawPaint.setStrokeCap(Paint.Cap.ROUND);
            drawPaint.setStrokeWidth(eraserSize * 2f);
            c.drawLine(x1, y1, x2, y2, drawPaint);
            drawPaint.setXfermode(null);
            return;
        }
        drawPaint.setXfermode(null);
        drawPaint.setColor(currentColor);
        if ("Highlighter".equals(brushType)) {
            drawPaint.setStyle(Paint.Style.STROKE);
            drawPaint.setStrokeCap(Paint.Cap.SQUARE);
            drawPaint.setAlpha(65);
            drawPaint.setStrokeWidth(brushSize * 5.5f);
            c.drawLine(x1, y1, x2, y2, drawPaint);
        } else if ("Airbrush".equals(brushType)) {
            drawPaint.setStyle(Paint.Style.FILL);
            drawPaint.setAlpha(85);
            float dist = (float) Math.hypot(x2 - x1, y2 - y1);
            int steps = Math.max(1, (int) (dist / 4f));
            float rad = Math.max(18f, brushSize * 3.8f);
            for (int s = 0; s <= steps; s++) {
                float cx = x1 + (x2 - x1) * (s / (float) steps);
                float cy = y1 + (y2 - y1) * (s / (float) steps);
                for (int i = 0; i < 18; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    float r = (float) Math.sqrt(rnd.nextDouble()) * rad;
                    c.drawCircle(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, 2.2f, drawPaint);
                }
            }
        } else if ("Brush".equals(brushType)) {
            drawPaint.setStyle(Paint.Style.STROKE);
            drawPaint.setStrokeCap(Paint.Cap.ROUND);
            float dist = (float) Math.hypot(x2 - x1, y2 - y1);
            float dynW = Math.max(12f, brushSize * 3.8f) * Math.max(0.55f, Math.min(1.25f, 1f - dist / 90f));
            double perp = Math.atan2(y2 - y1, x2 - x1) + Math.PI / 2;
            int count = 8;
            for (int i = 0; i < count; i++) {
                float off = ((i / (float) (count - 1)) - 0.5f) * dynW;
                float ox = (float) Math.cos(perp) * off;
                float oy = (float) Math.sin(perp) * off;
                drawPaint.setAlpha(i % 2 == 0 ? 215 : 115);
                drawPaint.setStrokeWidth(Math.max(2.2f, (dynW / count) * 1.45f));
                c.drawLine(x1 + ox, y1 + oy, x2 + ox, y2 + oy, drawPaint);
            }
        } else {
            drawPaint.setStyle(Paint.Style.STROKE);
            drawPaint.setStrokeCap(Paint.Cap.ROUND);
            drawPaint.setAlpha(255);
            drawPaint.setStrokeWidth(brushSize * 2f);
            c.drawLine(x1, y1, x2, y2, drawPaint);
        }
    }

    private void springBack() {
        float targetS = Math.min(Math.max(scale, 0.9f), 2.2f);
        if (Math.abs(targetS - 1f) < 0.08f) targetS = 1f;
        float maxPan = Math.max(0f, (targetS - 1f) * 280f);
        float targetX = targetS <= 1f ? 0f : Math.min(Math.max(panX, -maxPan), maxPan);
        float targetY = targetS <= 1f ? 0f : Math.min(Math.max(panY, -maxPan * 1.4f), maxPan * 1.4f);
        final float s0 = scale, x0 = panX, y0 = panY;
        final float s1 = targetS, x1 = targetX, y1 = targetY;
        android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(320);
        anim.setInterpolator(new android.view.animation.OvershootInterpolator(1.35f));
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            scale = s0 + (s1 - s0) * f;
            panX = x0 + (x1 - x0) * f;
            panY = y0 + (y1 - y0) * f;
            if (listener != null) listener.onZoom(Math.round(scale * 100));
            invalidate();
        });
        anim.start();
    }
}
