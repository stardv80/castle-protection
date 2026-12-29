package com.castleprotection.game;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.castleprotection.game.hex.Hex;
import com.castleprotection.game.model.Combat;
import com.castleprotection.game.model.GameState;
import com.castleprotection.game.model.Player;
import com.castleprotection.game.model.Terrain;
import com.castleprotection.game.model.Unit;
import com.castleprotection.game.model.UnitType;
import com.castleprotection.game.ui.HexBoardView;
import com.castleprotection.game.ui.UnitDragShadowBuilder;

import java.util.LinkedList;

/**
 * Glue between the XML layout and the GameState:
 *  - palette items declared in activity_main.xml (android:tag = UnitType name) become drag sources
 *  - the palette panel is also a drop target: drop a deployed unit there to refund it
 *  - buttons, phase/gold/info/log text views are refreshed on every GameState change
 */
public class MainActivity extends Activity implements GameState.Listener, HexBoardView.Listener {

    private static final int MAX_LOG_LINES = 8;
    // child order inside each palette item in activity_main.xml: <ImageView/> then <TextView/>
    private static final int PALETTE_ICON_INDEX = 0;
    private static final int PALETTE_LABEL_INDEX = 1;

    private final GameState game = new GameState();
    private final LinkedList<String> log = new LinkedList<>();

    private HexBoardView board;
    private ViewGroup palette;
    private View paletteScroll;
    private TextView txtPhase, txtGold, txtHint, txtInfo, txtLog;
    private Button btnPrimary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        board = findViewById(R.id.board);
        palette = findViewById(R.id.palette);
        paletteScroll = findViewById(R.id.paletteScroll);
        txtPhase = findViewById(R.id.txtPhase);
        txtGold = findViewById(R.id.txtGold);
        txtHint = findViewById(R.id.txtHint);
        txtInfo = findViewById(R.id.txtInfo);
        txtLog = findViewById(R.id.txtLog);
        btnPrimary = findViewById(R.id.btnPrimary);
        Button btnNewGame = findViewById(R.id.btnNewGame);

        game.setListener(this);
        board.setListener(this);
        setupPalette();

        btnPrimary.setOnClickListener(v -> onPrimaryButton());
        btnNewGame.setOnClickListener(v -> {
            log.clear();
            game.newGame();
            board.setGameState(game);
        });

        game.newGame();
        board.setGameState(game);
        updateUi();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            // immersive full screen; swipe from an edge to show the system bars temporarily
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    // ---- palette (XML drag sources) -----------------------------------------------------------

    private void setupPalette() {
        for (int i = 0; i < palette.getChildCount(); i++) {
            View item = palette.getChildAt(i);
            if (item.getTag() instanceof String) {
                bindPaletteItem(item, UnitType.valueOf((String) item.getTag()));
            }
        }
        paletteScroll.setOnDragListener(this::onPaletteDrag);
    }

    /**
     * A horizontal swipe on an item starts the drag; a vertical swipe is left to the ScrollView,
     * and a plain tap shows the unit's stats.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void bindPaletteItem(View item, UnitType type) {
        TextView label = (TextView) ((ViewGroup) item).getChildAt(PALETTE_LABEL_INDEX);
        label.setText(getString(R.string.palette_label, type.label, type.cost));

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        item.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        dragging = false;
                        v.setPressed(true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = Math.abs(e.getRawX() - downX);
                        float dy = Math.abs(e.getRawY() - downY);
                        if (!dragging && dx > slop && dx > dy) {
                            dragging = true;
                            v.setPressed(false);
                            startPaletteDrag(v, type);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setPressed(false);
                        if (!dragging) {
                            v.performClick();
                            txtInfo.setText(describeType(type));
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void startPaletteDrag(View source, UnitType type) {
        if (game.getPhase() != GameState.Phase.DEPLOY) return;
        if (game.getGold(game.getCurrentPlayer()) < type.cost) {
            onMessage("Not enough gold for a " + type.label + ".");
            return;
        }
        ClipData data = ClipData.newPlainText("unitType", type.name());
        UnitDragShadowBuilder shadow = new UnitDragShadowBuilder(
                source, board.getPainter(), type, game.getCurrentPlayer(), board.tokenSizePx());
        HexBoardView.startDragCompat(source, data, shadow, type);
    }

    /** Palette as drop target: dragging a deployed unit back here refunds it. */
    private boolean onPaletteDrag(View v, DragEvent e) {
        Object local = e.getLocalState();
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                return local instanceof Unit && game.getPhase() == GameState.Phase.DEPLOY;
            case DragEvent.ACTION_DRAG_ENTERED:
                v.setBackgroundColor(0x55FF5252);
                return true;
            case DragEvent.ACTION_DRAG_EXITED:
            case DragEvent.ACTION_DRAG_ENDED:
                v.setBackgroundColor(Color.TRANSPARENT);
                return true;
            case DragEvent.ACTION_DROP:
                return game.undeploy((Unit) local);
            default:
                return true;
        }
    }

    // ---- buttons ------------------------------------------------------------------------------

    private void onPrimaryButton() {
        switch (game.getPhase()) {
            case DEPLOY:
                game.finishDeployment();
                break;
            case BATTLE:
                board.clearSelection();
                game.endTurn();
                break;
            case GAME_OVER:
                log.clear();
                game.newGame();
                board.setGameState(game);
                break;
        }
    }

    // ---- GameState.Listener -------------------------------------------------------------------

    @Override
    public void onStateChanged() {
        if (board != null) board.refresh();
        updateUi();
    }

    @Override
    public void onMessage(String message) {
        log.addFirst(message);
        while (log.size() > MAX_LOG_LINES) log.removeLast();
        if (txtLog != null) txtLog.setText(android.text.TextUtils.join("\n", log));
    }

    // ---- HexBoardView.Listener ----------------------------------------------------------------

    @Override
    public void onSelectionChanged(Unit unit, Hex hex) {
        if (unit != null) {
            txtInfo.setText(describeUnit(unit));
        } else if (hex != null && game.getMap().contains(hex)) {
            txtInfo.setText(describeTerrain(game.getMap().get(hex)));
        } else {
            txtInfo.setText(R.string.info_default);
        }
    }

    // ---- UI refresh ---------------------------------------------------------------------------

    private void updateUi() {
        if (txtPhase == null || game.getMap() == null) return;
        Player p = game.getCurrentPlayer();
        txtPhase.setTextColor(p.lightColor);

        switch (game.getPhase()) {
            case DEPLOY:
                txtPhase.setText(getString(R.string.phase_deploy, p.label));
                txtGold.setText(getString(R.string.gold, game.getGold(p)));
                txtGold.setVisibility(View.VISIBLE);
                txtHint.setText(R.string.hint_deploy);
                paletteScroll.setVisibility(View.VISIBLE);
                btnPrimary.setText(p == Player.BLUE ? R.string.btn_done_blue : R.string.btn_done_red);
                break;
            case BATTLE:
                txtPhase.setText(getString(R.string.phase_battle, game.getTurn(), p.label));
                txtGold.setVisibility(View.GONE);
                txtHint.setText(R.string.hint_battle);
                paletteScroll.setVisibility(View.GONE);
                btnPrimary.setText(R.string.btn_end_turn);
                break;
            case GAME_OVER:
                Player w = game.getWinner();
                txtPhase.setTextColor(w.lightColor);
                txtPhase.setText(getString(R.string.phase_over, w.label));
                txtGold.setVisibility(View.GONE);
                txtHint.setText(R.string.hint_over);
                paletteScroll.setVisibility(View.GONE);
                btnPrimary.setText(R.string.btn_play_again);
                break;
        }

        // tint palette icons in the deploying player's colour, grey out what they can't afford
        ColorStateList tint = ColorStateList.valueOf(p.color);
        for (int i = 0; i < palette.getChildCount(); i++) {
            View item = palette.getChildAt(i);
            if (!(item.getTag() instanceof String)) continue;
            UnitType type = UnitType.valueOf((String) item.getTag());
            ImageView icon = (ImageView) ((ViewGroup) item).getChildAt(PALETTE_ICON_INDEX);
            icon.setBackgroundTintList(tint);
            item.setAlpha(game.getGold(p) >= type.cost ? 1f : 0.4f);
        }
    }

    // ---- descriptions -------------------------------------------------------------------------

    private String describeType(UnitType t) {
        return t.label + "  (cost " + t.cost + ")\n"
                + "HP " + t.maxHp + "  ATK " + t.attack + "  DEF " + t.defense + "\n"
                + "Move " + t.movement + "  Range " + rangeText(t.minRange, t.maxRange)
                + "  Energy " + t.maxEnergy + "\n"
                + t.description;
    }

    private String describeUnit(Unit u) {
        Terrain terrain = game.getMap().get(u.getPosition());
        StringBuilder sb = new StringBuilder()
                .append(u.owner.label).append(' ').append(u.type.label).append('\n')
                .append("HP ").append(u.getHp()).append('/').append(u.type.maxHp)
                .append("   Energy ").append(u.getEnergy()).append('/').append(u.type.maxEnergy).append('\n')
                .append("ATK ").append(u.type.attack).append("  DEF ").append(u.type.defense)
                .append("  Move ").append(u.type.movement)
                .append("  Range ").append(rangeText(u.type.minRange, Combat.maxRange(game.getMap(), u)))
                .append('\n')
                .append("On ").append(terrain.label);
        if (terrain.defenseBonus != 0) sb.append(" (").append(signed(terrain.defenseBonus)).append("% def)");
        sb.append('\n');
        if (game.getPhase() == GameState.Phase.BATTLE && u.owner == game.getCurrentPlayer()) {
            sb.append(u.canMove() ? "Can move. " : "")
                    .append(u.canAttack() ? "Can attack." : "")
                    .append(u.isExhausted() ? "Done for this turn." : "")
                    .append('\n');
        }
        sb.append(u.type.description);
        return sb.toString();
    }

    private String describeTerrain(Terrain t) {
        StringBuilder sb = new StringBuilder(t.label).append('\n');
        if (t.baseMoveCost == Terrain.IMPASSABLE) {
            sb.append("Impassable - cross at a bridge.");
            return sb.toString();
        }
        sb.append("Move cost ").append(t.moveCostFor(UnitType.FOOTMAN));
        int heavy = t.moveCostFor(UnitType.CAVALRY);
        if (heavy != t.moveCostFor(UnitType.FOOTMAN)) {
            sb.append(heavy == Terrain.IMPASSABLE
                    ? " (cavalry & catapults can't enter)"
                    : " (" + heavy + " for cavalry & catapults)");
        }
        sb.append("\nDefence ").append(signed(t.defenseBonus)).append('%');
        if (t.rangeBonus > 0) sb.append("\nRanged units get +").append(t.rangeBonus).append(" range here");
        return sb.toString();
    }

    private static String rangeText(int min, int max) {
        return min == max ? String.valueOf(min) : min + "-" + max;
    }

    private static String signed(int v) {
        return v > 0 ? "+" + v : String.valueOf(v);
    }
}
