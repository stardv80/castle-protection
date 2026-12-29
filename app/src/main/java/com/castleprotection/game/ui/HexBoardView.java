package com.castleprotection.game.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.LinearInterpolator;

import com.castleprotection.game.hex.Hex;
import com.castleprotection.game.hex.HexLayout;
import com.castleprotection.game.model.Combat;
import com.castleprotection.game.model.GameState;
import com.castleprotection.game.model.HexMap;
import com.castleprotection.game.model.Pathfinder;
import com.castleprotection.game.model.Player;
import com.castleprotection.game.model.Terrain;
import com.castleprotection.game.model.Unit;
import com.castleprotection.game.model.UnitType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Draws the hex battlefield and handles all board interaction.
 *
 * Input model:
 *   TAP   own unit            -> select it (white hexes = can move there, red rings = can attack)
 *   TAP   white hex           -> move the selected unit there (animated along its path)
 *   TAP   red-ringed enemy    -> attack it
 *   DRAG  own unit -> hex     -> same as tapping the destination (move / attack / reposition)
 *   DRAG  palette item -> hex -> deploy a new unit (the drag starts in MainActivity)
 *
 * All drags use the framework drag-and-drop API, so one OnDragListener handles both
 * palette -> board and board -> board drops. The drag "local state" tells them apart:
 *   UnitType = new unit from the palette, Unit = existing unit on the board.
 *
 * Reference: https://developer.android.com/guide/topics/ui/drag-drop
 *            https://developer.android.com/training/custom-views/custom-drawing
 */
public class HexBoardView extends View implements View.OnDragListener {

    public interface Listener {
        /** unit may be null (empty hex tapped); hex may be null (selection cleared). */
        void onSelectionChanged(Unit unit, Hex hex);
    }

    private static final long STEP_ANIM_MS = 160;
    private static final long FLOAT_TEXT_MS = 1200;

    private final HexLayout layout = new HexLayout();
    private UnitPainter painter;
    private int touchSlop;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint decoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path decoPath = new Path();

    private GameState state;
    private Listener listener;
    private Path[][] hexPaths;            // cached outlines, rebuilt when the view size changes

    // selection
    private Unit selected;
    private Hex selectedHex;
    private Pathfinder.Reachability reach;
    private final Set<Hex> attackHexes = new HashSet<>();

    // drag & drop
    private Hex hoverHex;
    private boolean hoverValid;
    private Unit draggingUnit;

    // raw touch tracking (to tell a tap from the start of a drag)
    private float downX, downY;
    private Hex downHex;
    private Unit downUnit;
    private boolean dragStarted;

    // movement animation
    private Unit animUnit;
    private List<Hex> animPath;
    private float animProgress;

    private final List<FloatingText> floatingTexts = new ArrayList<>();

    private static final class FloatingText {
        final float x, y;
        final String text;
        final int color;
        final long start = SystemClock.uptimeMillis();

        FloatingText(float x, float y, String text, int color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
        }
    }

    public HexBoardView(Context context) {
        super(context);
        init(context);
    }

    public HexBoardView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public HexBoardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        painter = new UnitPainter(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setOnDragListener(this);

        fillPaint.setStyle(Paint.Style.FILL);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(0x66000000);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeJoin(Paint.Join.ROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setShadowLayer(4f, 0f, 0f, Color.BLACK);
    }

    // ---- public API ---------------------------------------------------------------------------

    public void setGameState(GameState state) {
        this.state = state;
        clearSelection();
        rebuildGeometry();
        invalidate();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public UnitPainter getPainter() {
        return painter;
    }

    /** Pixel size for drag shadows so they match tokens on the board. */
    public int tokenSizePx() {
        return Math.round(layout.getSize() * 1.5f);
    }

    /** Call after any GameState change: re-validates the selection and redraws. */
    public void refresh() {
        if (state == null) return;
        if (selected != null && (!state.getUnits().contains(selected)
                || state.getPhase() == GameState.Phase.GAME_OVER)) {
            select(null, null);
        } else if (selected != null) {
            select(selected, selected.getPosition());
        }
        invalidate();
    }

    public void clearSelection() {
        select(null, null);
    }

    /** Starts a framework drag; picks the non-deprecated call on API 24+. */
    @SuppressWarnings("deprecation")
    public static boolean startDragCompat(View source, ClipData data, View.DragShadowBuilder shadow,
                                          Object localState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return source.startDragAndDrop(data, shadow, localState, 0);
        }
        return source.startDrag(data, shadow, localState, 0);
    }

    // ---- geometry -----------------------------------------------------------------------------

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildGeometry();
    }

    private void rebuildGeometry() {
        if (state == null || state.getMap() == null || getWidth() == 0) return;
        HexMap map = state.getMap();
        float density = getResources().getDisplayMetrics().density;
        layout.fit(getWidth(), getHeight(), map.cols(), map.rows(), 6 * density);
        hexPaths = new Path[map.rows()][map.cols()];
        for (int r = 0; r < map.rows(); r++) {
            for (int c = 0; c < map.cols(); c++) {
                hexPaths[r][c] = layout.hexPath(new Hex(c, r), 0.5f);
            }
        }
        float size = layout.getSize();
        gridPaint.setStrokeWidth(Math.max(1f, size * 0.04f));
        outlinePaint.setStrokeWidth(Math.max(2f, size * 0.1f));
        textPaint.setTextSize(size * 0.6f);
    }

    // ---- drawing ------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        if (state == null || hexPaths == null) return;
        HexMap map = state.getMap();
        float size = layout.getSize();
        GameState.Phase phase = state.getPhase();
        Player current = state.getCurrentPlayer();

        // 1. terrain
        for (int r = 0; r < map.rows(); r++) {
            for (int c = 0; c < map.cols(); c++) {
                Hex h = new Hex(c, r);
                Terrain t = map.get(h);
                fillPaint.setColor(t.color);
                fillPaint.setAlpha(0xE6);   // let the background shine through a bit
                canvas.drawPath(hexPaths[r][c], fillPaint);
                drawTerrainDecoration(canvas, t, layout.centerX(h), layout.centerY(h), size);
                canvas.drawPath(hexPaths[r][c], gridPaint);
            }
        }

        // 2. deployment zone of the deploying player
        if (phase == GameState.Phase.DEPLOY) {
            fillPaint.setColor(current.lightColor);
            fillPaint.setAlpha(0x55);
            for (int r = 0; r < map.rows(); r++) {
                for (int c = 0; c < map.cols(); c++) {
                    if (state.isInDeployZone(current, new Hex(c, r))) canvas.drawPath(hexPaths[r][c], fillPaint);
                }
            }
        }

        // 3. movement range
        if (reach != null && animUnit == null) {
            fillPaint.setColor(0x70FFFFFF);
            for (Hex h : reach.destinations()) canvas.drawPath(pathOf(h), fillPaint);
        }

        // 4. attackable enemies
        outlinePaint.setColor(0xFFFF1744);
        for (Hex h : attackHexes) canvas.drawPath(pathOf(h), outlinePaint);

        // 5. selection
        if (selectedHex != null && map.contains(selectedHex)) {
            outlinePaint.setColor(0xFFFFEB3B);
            canvas.drawPath(pathOf(selectedHex), outlinePaint);
        }

        // 6. drop target under the finger while dragging
        if (hoverHex != null) {
            outlinePaint.setColor(hoverValid ? 0xFF00E676 : 0xFFFF5252);
            canvas.drawPath(pathOf(hoverHex), outlinePaint);
        }

        // 7. units
        float radius = size * 0.6f;
        for (Unit u : state.getUnits()) {
            if (u == animUnit) continue;
            float alpha = 1f;
            if (u == draggingUnit) alpha = 0.35f;
            else if (phase == GameState.Phase.BATTLE && u.owner == current && u.isExhausted()) alpha = 0.55f;
            painter.drawUnit(canvas, u, layout.centerX(u.getPosition()), layout.centerY(u.getPosition()), radius, alpha);
        }
        if (animUnit != null && animPath != null && !animPath.isEmpty()) {
            int i = Math.min((int) animProgress, animPath.size() - 1);
            int j = Math.min(i + 1, animPath.size() - 1);
            float f = animProgress - i;
            Hex a = animPath.get(i);
            Hex b = animPath.get(j);
            float x = layout.centerX(a) + (layout.centerX(b) - layout.centerX(a)) * f;
            float y = layout.centerY(a) + (layout.centerY(b) - layout.centerY(a)) * f;
            painter.drawUnit(canvas, animUnit, x, y, radius, 1f);
        }

        // 8. floating damage numbers
        drawFloatingTexts(canvas, size);
    }

    private Path pathOf(Hex h) {
        return hexPaths[h.row][h.col];
    }

    /** Simple procedural pictograms so terrain is recognisable without image assets. */
    private void drawTerrainDecoration(Canvas canvas, Terrain t, float cx, float cy, float s) {
        decoPaint.setStyle(Paint.Style.FILL);
        switch (t) {
            case FOREST:
                drawTree(canvas, cx - s * 0.33f, cy + s * 0.12f, s * 0.3f);
                drawTree(canvas, cx + s * 0.3f, cy + s * 0.18f, s * 0.28f);
                drawTree(canvas, cx, cy - s * 0.2f, s * 0.32f);
                break;
            case MOUNTAIN:
                drawPeak(canvas, cx - s * 0.2f, cy + s * 0.35f, s * 0.42f, s * 0.7f);
                drawPeak(canvas, cx + s * 0.25f, cy + s * 0.35f, s * 0.32f, s * 0.5f);
                break;
            case HILL:
                decoPaint.setColor(0xFF8D6E63);
                decoPath.reset();
                decoPath.moveTo(cx - s * 0.6f, cy + s * 0.3f);
                decoPath.quadTo(cx - s * 0.25f, cy - s * 0.35f, cx + s * 0.1f, cy + s * 0.3f);
                decoPath.close();
                canvas.drawPath(decoPath, decoPaint);
                decoPath.reset();
                decoPath.moveTo(cx - s * 0.1f, cy + s * 0.3f);
                decoPath.quadTo(cx + s * 0.25f, cy - s * 0.15f, cx + s * 0.6f, cy + s * 0.3f);
                decoPath.close();
                canvas.drawPath(decoPath, decoPaint);
                break;
            case RIVER:
                drawWaves(canvas, cx, cy, s);
                break;
            case BRIDGE:
                drawWaves(canvas, cx, cy, s);
                decoPaint.setStyle(Paint.Style.FILL);
                decoPaint.setColor(0xFF8D6E63);
                canvas.drawRect(cx - s * 0.75f, cy - s * 0.28f, cx + s * 0.75f, cy + s * 0.28f, decoPaint);
                decoPaint.setColor(0xFF5D4037);
                decoPaint.setStrokeWidth(Math.max(1f, s * 0.05f));
                for (int i = -3; i <= 3; i++) {
                    float x = cx + i * s * 0.2f;
                    canvas.drawLine(x, cy - s * 0.28f, x, cy + s * 0.28f, decoPaint);
                }
                break;
            default:
                break;
        }
    }

    private void drawTree(Canvas canvas, float x, float baseY, float h) {
        decoPaint.setColor(0xFF4E342E);
        canvas.drawRect(x - h * 0.08f, baseY, x + h * 0.08f, baseY + h * 0.3f, decoPaint);
        decoPaint.setColor(0xFF1B5E20);
        decoPath.reset();
        decoPath.moveTo(x, baseY - h);
        decoPath.lineTo(x + h * 0.45f, baseY);
        decoPath.lineTo(x - h * 0.45f, baseY);
        decoPath.close();
        canvas.drawPath(decoPath, decoPaint);
    }

    private void drawPeak(Canvas canvas, float x, float baseY, float halfWidth, float height) {
        decoPaint.setColor(0xFF546E7A);
        decoPath.reset();
        decoPath.moveTo(x, baseY - height);
        decoPath.lineTo(x + halfWidth, baseY);
        decoPath.lineTo(x - halfWidth, baseY);
        decoPath.close();
        canvas.drawPath(decoPath, decoPaint);
        decoPaint.setColor(0xFFFFFFFF);   // snow cap
        decoPath.reset();
        decoPath.moveTo(x, baseY - height);
        decoPath.lineTo(x + halfWidth * 0.33f, baseY - height * 0.67f);
        decoPath.lineTo(x - halfWidth * 0.33f, baseY - height * 0.67f);
        decoPath.close();
        canvas.drawPath(decoPath, decoPaint);
    }

    private void drawWaves(Canvas canvas, float cx, float cy, float s) {
        decoPaint.setStyle(Paint.Style.STROKE);
        decoPaint.setStrokeWidth(Math.max(1f, s * 0.07f));
        decoPaint.setColor(0xFFBBDEFB);
        for (int k = -1; k <= 1; k += 2) {
            float y = cy + k * s * 0.3f;
            decoPath.reset();
            decoPath.moveTo(cx - s * 0.5f, y);
            decoPath.quadTo(cx - s * 0.25f, y - s * 0.15f, cx, y);
            decoPath.quadTo(cx + s * 0.25f, y + s * 0.15f, cx + s * 0.5f, y);
            canvas.drawPath(decoPath, decoPaint);
        }
        decoPaint.setStyle(Paint.Style.FILL);
    }

    private void addFloatingText(Hex at, String text, int color) {
        floatingTexts.add(new FloatingText(layout.centerX(at), layout.centerY(at), text, color));
        postInvalidateOnAnimation();
    }

    private void drawFloatingTexts(Canvas canvas, float size) {
        long now = SystemClock.uptimeMillis();
        Iterator<FloatingText> it = floatingTexts.iterator();
        while (it.hasNext()) {
            FloatingText ft = it.next();
            float t = (now - ft.start) / (float) FLOAT_TEXT_MS;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            textPaint.setColor(ft.color);
            textPaint.setAlpha(Math.round(255 * (1f - t)));
            canvas.drawText(ft.text, ft.x, ft.y - size * 0.5f - t * size, textPaint);
        }
        if (!floatingTexts.isEmpty()) postInvalidateOnAnimation();
    }

    // ---- selection ----------------------------------------------------------------------------

    private void select(Unit unit, Hex hex) {
        selected = unit;
        selectedHex = hex;
        reach = null;
        attackHexes.clear();
        if (unit != null && state.getPhase() == GameState.Phase.BATTLE
                && unit.owner == state.getCurrentPlayer()) {
            reach = state.reachableFor(unit);
            for (Unit target : state.attackTargets(unit)) attackHexes.add(target.getPosition());
        }
        if (listener != null) listener.onSelectionChanged(unit, hex);
        invalidate();
    }

    // ---- touch: taps and starting drags of board units -----------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (state == null) return false;
        if (animUnit != null) return true;   // ignore input while a unit is walking

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                downHex = layout.pixelToHex(downX, downY);
                downUnit = draggableUnitAt(downHex);
                dragStarted = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (downUnit != null && !dragStarted
                        && Math.hypot(e.getX() - downX, e.getY() - downY) > touchSlop) {
                    dragStarted = true;
                    startUnitDrag(downUnit);
                }
                return true;

            case MotionEvent.ACTION_UP:
                if (!dragStarted) {
                    performClick();
                    handleTap(downHex);
                }
                downUnit = null;
                return true;

            case MotionEvent.ACTION_CANCEL:
                downUnit = null;
                dragStarted = false;
                return true;

            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private Unit draggableUnitAt(Hex h) {
        Unit u = state.unitAt(h);
        if (u == null || u.owner != state.getCurrentPlayer()) return null;
        switch (state.getPhase()) {
            case DEPLOY:
                return u.type.isDeployable() ? u : null;
            case BATTLE:
                return (u.canMove() || u.canAttack()) ? u : null;
            default:
                return null;
        }
    }

    private void startUnitDrag(Unit unit) {
        if (state.getPhase() == GameState.Phase.BATTLE) select(unit, unit.getPosition());
        ClipData data = ClipData.newPlainText("unit", unit.type.name());
        UnitDragShadowBuilder shadow =
                new UnitDragShadowBuilder(this, painter, unit.type, unit.owner, tokenSizePx());
        if (startDragCompat(this, data, shadow, unit)) {
            draggingUnit = unit;
            invalidate();
        }
    }

    private void handleTap(Hex hex) {
        HexMap map = state.getMap();
        if (!map.contains(hex)) {
            select(null, null);
            return;
        }
        Unit tapped = state.unitAt(hex);
        Player current = state.getCurrentPlayer();

        if (state.getPhase() == GameState.Phase.BATTLE && selected != null && selected.owner == current) {
            if (tapped != null && tapped.owner != current && attackHexes.contains(hex)) {
                performAttack(selected, tapped);
                return;
            }
            if (tapped == null && reach != null && reach.isDestination(hex)) {
                performMove(selected, hex);
                return;
            }
        }
        select(tapped, hex);   // also shows info for enemies and empty terrain
    }

    // ---- actions ------------------------------------------------------------------------------

    private void performMove(final Unit unit, Hex destination) {
        Pathfinder.Reachability r = reach;
        final List<Hex> path = r.pathTo(destination);
        if (!state.move(unit, destination, r)) return;

        animUnit = unit;
        animPath = path;
        animProgress = 0f;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, Math.max(1, path.size() - 1));
        anim.setDuration(STEP_ANIM_MS * Math.max(1, path.size() - 1));
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            animProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                animUnit = null;
                animPath = null;
                select(unit, unit.getPosition());   // keep it selected so it can attack next
            }
        });
        anim.start();
    }

    private void performAttack(Unit attacker, Unit defender) {
        Hex attackerHex = attacker.getPosition();
        Hex defenderHex = defender.getPosition();
        Combat.Result result = state.attack(attacker, defender);
        if (result == null) return;

        addFloatingText(defenderHex, "-" + result.damage, 0xFFFFEB3B);
        if (result.counterDamage > 0) addFloatingText(attackerHex, "-" + result.counterDamage, 0xFFFF8A80);
        if (attacker.isAlive()) select(attacker, attackerHex);
        else select(null, null);
    }

    // ---- drag & drop target -------------------------------------------------------------------

    @Override
    public boolean onDrag(View v, DragEvent e) {
        if (state == null) return false;
        Object local = e.getLocalState();

        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                // returning true = "I want the rest of the events for this drag"
                return local instanceof UnitType || local instanceof Unit;

            case DragEvent.ACTION_DRAG_ENTERED:
            case DragEvent.ACTION_DRAG_LOCATION: {
                Hex h = layout.pixelToHex(e.getX(), e.getY());
                if (!state.getMap().contains(h)) h = null;
                if (h == null ? hoverHex != null : !h.equals(hoverHex)) {
                    hoverHex = h;
                    hoverValid = h != null && dropError(local, h) == null;
                    invalidate();
                }
                return true;
            }

            case DragEvent.ACTION_DRAG_EXITED:
                hoverHex = null;
                invalidate();
                return true;

            case DragEvent.ACTION_DROP: {
                hoverHex = null;
                Hex target = layout.pixelToHex(e.getX(), e.getY());
                return handleDrop(local, target);
            }

            case DragEvent.ACTION_DRAG_ENDED:
                hoverHex = null;
                draggingUnit = null;
                invalidate();
                return true;

            default:
                return false;
        }
    }

    /** @return null when dropping {@code local} on {@code hex} is legal, otherwise the reason. */
    private String dropError(Object local, Hex hex) {
        if (local instanceof UnitType) return state.checkDeploy((UnitType) local, hex);
        if (!(local instanceof Unit)) return "Unknown item.";
        Unit unit = (Unit) local;

        if (state.getPhase() == GameState.Phase.DEPLOY) return state.checkRelocate(unit, hex);
        if (state.getPhase() != GameState.Phase.BATTLE) return "The game is over.";
        if (hex.equals(unit.getPosition())) return "";
        Unit target = state.unitAt(hex);
        if (target != null && target.owner != unit.owner) {
            return attackHexes.contains(hex) ? null : "Target out of range.";
        }
        return (reach != null && reach.isDestination(hex)) ? null : "Can't move there.";
    }

    private boolean handleDrop(Object local, Hex hex) {
        if (!state.getMap().contains(hex)) return false;

        if (local instanceof UnitType) {
            return state.deploy((UnitType) local, hex);
        }
        if (!(local instanceof Unit)) return false;
        Unit unit = (Unit) local;

        if (state.getPhase() == GameState.Phase.DEPLOY) {
            return state.relocate(unit, hex);
        }
        String error = dropError(unit, hex);
        if (error != null) {
            if (!error.isEmpty()) state.info(error);
            return false;
        }
        Unit target = state.unitAt(hex);
        if (target != null) performAttack(unit, target);
        else performMove(unit, hex);
        return true;
    }
}
