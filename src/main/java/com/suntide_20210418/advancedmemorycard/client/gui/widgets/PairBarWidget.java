package com.suntide_20210418.advancedmemorycard.client.gui.widgets;

import com.suntide_20210418.advancedmemorycard.client.gui.GuiDraw;
import com.suntide_20210418.advancedmemorycard.client.gui.P2PTypeNames;
import com.suntide_20210418.advancedmemorycard.config.ModConfigs;
import com.suntide_20210418.advancedmemorycard.p2p.ChannelInfo;
import com.suntide_20210418.advancedmemorycard.p2p.P2PChannelUsage;
import com.suntide_20210418.advancedmemorycard.p2p.P2PInfo;
import com.suntide_20210418.advancedmemorycard.utils.ActionStatus;
import com.suntide_20210418.advancedmemorycard.utils.TranslateHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 配对条：源设备 → 目标频段。
 *
 * <p>1.7.10 移植：基准 1.21.1 / 1.20.1 的控件写的是 {@code GuiGraphics} + {@code AbstractWidget}，
 * 这里改为继承本仓的 {@link Widget} 基类，用 {@link GuiDraw} 画矩形与文字，色值走
 * {@code ModConfigs.getClientConfig().palette*}（int 字段）。语义与坐标布局与基准完全一致。
 */
public class PairBarWidget extends Widget {

    private static final int SLOT_Y = 2;
    private static final int SLOT_H = 29;
    private static final int SRC_X = 2;
    private static final int SLOT_W = 192;
    private static final int ARROW_X = 196;
    private static final int ARROW_W = 28;
    private static final int TGT_X = 226;
    private static final int STATUS_Y = 36;

    private static final int DROPDOWN_MAX_ROWS = 7;
    private static final int DROPDOWN_ROW_H = 14;

    public interface Callback {
        /** 清空源设备（UI 侧只清显示，服务端仍保留原锚点） */
        void onSourceCleared();

        /** 目标频段被选中（点击下拉项或树里的频段行） */
        void onTargetChanged(String frequency);

        /** 请求为源设备分配一个全新频段 */
        void onNewFrequency();
    }

    private P2PInfo source;
    /** 配对源数量：>1 表示 Ctrl 多选 */
    private int sourceCount = 0;
    private String sourceType;
    private String targetFrequency;
    private String targetAlias;
    /** 目标频段所属的 P2P 类型；换配对源时用它判断要不要清空。 */
    private String targetType;
    private List<ChannelInfo> channels = new ArrayList<>();
    private int statusCode = ActionStatus.NONE;
    private String statusParam = "";

    private boolean dropdownOpen = false;
    private int dropdownScroll = 0;
    private int hoveredSlot = -1;      // 0 = 源槽, 1 = 目标槽
    private int hoveredRow = -1;

    private Callback callback;

    public PairBarWidget(int x, int y, int width, int height) {
        super(x, y, width, height);
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    // ==================== 数据 ====================

    public void setSource(P2PInfo source) {
        setSources(source == null ? Collections.emptyList() : Collections.singletonList(source));
    }

    /** 设置配对源（可能多台）。多选时源槽显示数量与类型。 */
    public void setSources(List<P2PInfo> sources) {
        int count = sources == null ? 0 : sources.size();
        this.sourceCount = count;
        this.source = count == 0 ? null : sources.get(0);
        this.sourceType = this.source == null ? null : this.source.p2pType();
    }

    public int getSourceCount() {
        return sourceCount;
    }

    public P2PInfo getSource() {
        return source;
    }

    public void setChannels(List<ChannelInfo> channels) {
        List<ChannelInfo> sorted = new ArrayList<>(channels == null ? Collections.emptyList() : channels);
        sorted.sort(Comparator.comparingInt(c -> {
            try {
                return Integer.parseInt(c.frequency(), 16);
            } catch (NumberFormatException e) {
                return Integer.MAX_VALUE;
            }
        }));
        this.channels = sorted;
    }

    public void setStatus(int code, String param) {
        this.statusCode = code;
        this.statusParam = param == null ? "" : param;
    }

    public void setTarget(String frequency, String alias) {
        setTarget(frequency, alias, null);
    }

    public void setTarget(String frequency, String alias, String type) {
        this.targetFrequency = frequency;
        this.targetAlias = alias;
        this.targetType = type;
        this.dropdownOpen = false;
    }

    /** 目标频段所属的 P2P 类型；未选目标时为 null。 */
    public String getTargetType() {
        return targetFrequency == null ? null : targetType;
    }

    public void clearTarget() {
        this.targetFrequency = null;
        this.targetAlias = null;
        this.targetType = null;
    }

    public String getTargetFrequency() {
        return targetFrequency;
    }

    public boolean isReady() {
        return source != null && targetFrequency != null && !"0000".equals(targetFrequency);
    }

    public boolean isDropdownOpen() {
        return dropdownOpen;
    }

    public void closeDropdown() {
        dropdownOpen = false;
        hoveredRow = -1;
    }

    /** 树里点中频段行时，直接把它填进目标槽 —— 这是配对的主路径 */
    public void pickChannel(ChannelInfo info) {
        pickChannel(info, info == null ? null : info.p2pType());
    }

    /**
     * @param groupType 这个频段在树里挂在哪个类型分组下。
     *                  不能直接用 {@code info.p2pType()}：它取的是该频段里“第一台设备”的类型，
     *                  而 AE2 允许同一频段混装不同类型的隧道，于是界面上明明在「ME P2P 隧道」
     *                  分组里点的频段，内部类型却可能被判成物品隧道，接着点同组设备就被误清空。
     */
    public void pickChannel(ChannelInfo info, String groupType) {
        if (info == null) return;
        setTarget(info.frequency(), info.alias(), groupType != null ? groupType : info.p2pType());
    }

    // ==================== 渲染 ====================

    private int srcX() {
        return x + SRC_X;
    }

    private int tgtX() {
        return x + TGT_X;
    }

    private int slotY() {
        return y + SLOT_Y;
    }

    public void render(double mouseX, double mouseY, float partialTick) {
        if (!visible) return;

        int surface = ModConfigs.getClientConfig().paletteSurface;
        int surfaceHover = ModConfigs.getClientConfig().paletteSurfaceHover;
        int primary = ModConfigs.getClientConfig().paletteTextPrimary;
        int secondary = ModConfigs.getClientConfig().paletteTextSecondary;
        int tertiary = ModConfigs.getClientConfig().paletteTextTertiary;
        int accent = ModConfigs.getClientConfig().paletteAccent;
        int divider = ModConfigs.getClientConfig().paletteDivider;

        hoveredSlot = -1;
        if (!dropdownOpen) {
            if (isOver(mouseX, mouseY, srcX(), slotY(), SLOT_W, SLOT_H)) hoveredSlot = 0;
            else if (isOver(mouseX, mouseY, tgtX(), slotY(), SLOT_W, SLOT_H)) hoveredSlot = 1;
        }

        // ---- 源槽 ----
        GuiDraw.fill(srcX(), slotY(), srcX() + SLOT_W, slotY() + SLOT_H,
                hoveredSlot == 0 ? surfaceHover : surface);
        GuiDraw.drawString(TranslateHelper.Pair.source(), srcX() + 6, slotY() + 4, secondary);

        if (source != null) {
            String meta;
            String name;
            if (sourceCount > 1) {
                // 多选：显示台数 + 类型译名
                meta = P2PTypeNames.string(sourceType);
                name = TranslateHelper.Pair.sourceMulti(String.valueOf(sourceCount));
            } else {
                String freq = source.frequency();
                String role = TranslateHelper.translate(source.isOutput()
                        ? TranslateHelper.Keys.STATUS_OUTPUT
                        : TranslateHelper.Keys.STATUS_INPUT);
                meta = freq + " " + role;
                name = source.name() == null || source.name().isEmpty()
                        ? source.toShortString()
                        : source.name();
            }
            GuiDraw.drawString(meta, srcX() + SLOT_W - 6 - GuiDraw.width(meta), slotY() + 4, secondary);
            name = fit(name, SLOT_W - 12);
            GuiDraw.drawString(name, srcX() + 6, slotY() + 16, primary);

            // 清除按钮
            int cx = srcX() + SLOT_W - 10;
            int cy = slotY() + SLOT_H - 11;
            boolean overX = isOver(mouseX, mouseY, cx - 2, cy - 2, 10, 10);
            drawCross(cx, cy, overX ? accent : tertiary);
        } else {
            GuiDraw.drawString(TranslateHelper.Pair.sourcePlaceholder(),
                    srcX() + 6, slotY() + 16, tertiary);
        }

        // ---- 箭头 ----
        int ax = x + ARROW_X;
        int ay = slotY() + SLOT_H / 2;
        boolean ready = isReady();
        int arrowColor = ready ? accent : divider;
        GuiDraw.fill(ax + 4, ay - 1, ax + 20, ay, arrowColor);
        GuiDraw.fill(ax + 16, ay - 3, ax + 17, ay + 2, arrowColor);
        GuiDraw.fill(ax + 17, ay - 2, ax + 18, ay + 1, arrowColor);
        GuiDraw.fill(ax + 18, ay - 1, ax + 19, ay, arrowColor);

        // ---- 目标槽 ----
        GuiDraw.fill(tgtX(), slotY(), tgtX() + SLOT_W, slotY() + SLOT_H,
                hoveredSlot == 1 || dropdownOpen ? surfaceHover : surface);
        GuiDraw.drawString(TranslateHelper.Pair.target(), tgtX() + 6, slotY() + 4, secondary);

        if (targetFrequency != null) {
            String meta = targetAlias != null && !targetAlias.equals(targetFrequency)
                    ? targetAlias
                    : "";
            meta = (meta.isEmpty() ? "" : meta + " · ") + targetFrequency;
            meta = fit(meta, SLOT_W - 24);
            GuiDraw.drawString(meta, tgtX() + 6, slotY() + 16, primary);
            drawCross(tgtX() + SLOT_W - 10, slotY() + SLOT_H - 11, tertiary);
        } else {
            GuiDraw.drawString(TranslateHelper.Pair.targetPlaceholder(),
                    tgtX() + 6, slotY() + 16, tertiary);
        }
        // 下拉箭头
        int chevX = tgtX() + SLOT_W - 14;
        int chevY = slotY() + 6;
        GuiDraw.fill(chevX, chevY, chevX + 5, chevY + 1, secondary);
        GuiDraw.fill(chevX + 1, chevY + 1, chevX + 4, chevY + 2, secondary);
        GuiDraw.fill(chevX + 2, chevY + 2, chevX + 3, chevY + 3, secondary);

        // ---- 状态行 ----
        int sev = ActionStatus.severity(statusCode);
        int statusColor;
        if (sev == ActionStatus.SEV_OK) {
            statusColor = ModConfigs.getClientConfig().paletteStatusOk;
        } else if (sev == ActionStatus.SEV_WARN) {
            statusColor = ModConfigs.getClientConfig().paletteStatusWarn;
        } else if (sev == ActionStatus.SEV_ERROR) {
            statusColor = ModConfigs.getClientConfig().paletteStatusDanger;
        } else {
            statusColor = secondary;
        }
        int dotX = x + 2;
        int dotY = y + STATUS_Y + 2;
        GuiDraw.fill(dotX, dotY, dotX + 5, dotY + 5, statusColor);
        String message = ActionStatus.message(statusCode, statusParam);
        GuiDraw.drawString(message, x + 11, y + STATUS_Y, statusColor);
    }

    /** 浮层必须在所有 widget 之后画，否则会被树/面板盖住。由 Screen 在 render 后调用。 */
    public void renderOverlay(double mouseX, double mouseY) {
        if (!dropdownOpen) return;

        int x = tgtX();
        int y = slotY() + SLOT_H + 1;
        int w = SLOT_W;
        List<Row> rows = buildRows();
        int visibleRows = Math.min(rows.size(), DROPDOWN_MAX_ROWS);
        int h = visibleRows * DROPDOWN_ROW_H + 4;

        int shadow = ModConfigs.getClientConfig().paletteOverlayShadow;
        int bg = ModConfigs.getClientConfig().paletteOverlayBg;
        int border = ModConfigs.getClientConfig().paletteOverlayBorder;
        int primary = ModConfigs.getClientConfig().paletteTextPrimary;
        int secondary = ModConfigs.getClientConfig().paletteTextSecondary;
        int accent = ModConfigs.getClientConfig().paletteAccent;
        int warn = ModConfigs.getClientConfig().paletteStatusWarn;

        GuiDraw.fill(x + 2, y + 2, x + w + 2, y + h + 2, shadow);
        GuiDraw.fill(x, y, x + w, y + h, bg);
        // 1px 描边
        GuiDraw.fill(x, y, x + w, y + 1, border);
        GuiDraw.fill(x, y + h - 1, x + w, y + h, border);
        GuiDraw.fill(x, y, x + 1, y + h, border);
        GuiDraw.fill(x + w - 1, y, x + w, y + h, border);

        int maxScroll = Math.max(0, rows.size() - DROPDOWN_MAX_ROWS);
        dropdownScroll = Math.max(0, Math.min(dropdownScroll, maxScroll));

        hoveredRow = -1;
        for (int i = 0; i < visibleRows; i++) {
            int idx = dropdownScroll + i;
            Row row = rows.get(idx);
            int rowY = y + 2 + i * DROPDOWN_ROW_H;
            boolean over = mouseX >= x && mouseX < x + w && mouseY >= rowY && mouseY < rowY + DROPDOWN_ROW_H;
            if (over) hoveredRow = idx;

            if (row.isNewFrequency) {
                GuiDraw.fill(x + 1, rowY - 1, x + w - 1, rowY, border);
            }
            if (over) {
                GuiDraw.fill(x + 1, rowY, x + w - 1, rowY + DROPDOWN_ROW_H, accent);
            }
            int color = over ? 0xFFFFFFFF : (row.current ? accent : primary);
            String label = row.label;
            if (!row.isNewFrequency && row.frequency != null) {
                String rightText = row.rightText != null ? row.rightText : row.frequency;
                int rightW = GuiDraw.width(rightText);
                int rightColor = over ? 0xFFD7DEEC : (row.lowChannels ? warn : secondary);
                GuiDraw.drawString(rightText, x + w - 6 - rightW, rowY + 3, rightColor);
                label = fit(label, w - 12 - rightW - 6);
            }
            GuiDraw.drawString(label, x + 6, rowY + 3, color);
        }

        // 滚动提示
        if (rows.size() > DROPDOWN_MAX_ROWS) {
            int trackX = x + w - 3;
            GuiDraw.fill(trackX, y + 2, trackX + 1, y + h - 2, border);
            int thumbH = Math.max(6, (h - 4) * DROPDOWN_MAX_ROWS / rows.size());
            int thumbY = y + 2 + (h - 4 - thumbH) * dropdownScroll / Math.max(1, maxScroll);
            GuiDraw.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, accent);
        }
    }

    // ==================== 交互 ====================

    /** @return true 表示浮层吃掉了这次点击 */
    public boolean handleOverlayClick(double mouseX, double mouseY, int button) {
        if (!dropdownOpen) return false;
        if (button != 0) {
            dropdownOpen = false;
            return false;
        }

        int x = tgtX();
        int y = slotY() + SLOT_H + 1;
        int w = SLOT_W;
        List<Row> rows = buildRows();
        int visibleRows = Math.min(rows.size(), DROPDOWN_MAX_ROWS);
        int h = visibleRows * DROPDOWN_ROW_H + 4;

        // 点在浮层外面：不在这里收。收起交给 widget 自己的 mouseClicked 处理，
        // 否则“先关再开”会把目标槽点成永远展开（第一次点关、第二次点又被打开）。
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            return false;
        }

        int rowIndex = (int) ((mouseY - y - 2) / DROPDOWN_ROW_H);
        int idx = dropdownScroll + rowIndex;
        if (idx >= 0 && idx < rows.size()) {
            Row row = rows.get(idx);
            if (row.isNewFrequency) {
                if (callback != null) callback.onNewFrequency();
            } else if (row.frequency != null) {
                setTarget(row.frequency, row.alias, row.type);
                if (callback != null) callback.onTargetChanged(row.frequency);
            }
        }
        dropdownOpen = false;
        return true;
    }

    public boolean handleOverlayScroll(double delta) {
        if (!dropdownOpen) return false;
        dropdownScroll -= (int) Math.signum(delta);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!visible) return false;

        // 源槽的 ×
        if (source != null
                && isOver(mouseX, mouseY, srcX() + SLOT_W - 12, slotY() + SLOT_H - 13, 12, 12)) {
            if (callback != null) callback.onSourceCleared();
            return true;
        }

        // 目标槽的 ×
        if (targetFrequency != null
                && isOver(mouseX, mouseY, tgtX() + SLOT_W - 12, slotY() + SLOT_H - 13, 12, 12)) {
            clearTarget();
            return true;
        }

        // 目标槽：再点一次收起频段列表
        if (isOver(mouseX, mouseY, tgtX(), slotY(), SLOT_W, SLOT_H)) {
            dropdownOpen = !dropdownOpen;
            dropdownScroll = 0;
            return true;
        }

        // 点别处：收起频段列表，但不吃掉这次点击，树和面板照常响应
        if (dropdownOpen) {
            dropdownOpen = false;
        }

        if (isOver(mouseX, mouseY, srcX(), slotY(), SLOT_W, SLOT_H)) {
            // 点源槽本身不做事，但吃掉点击避免穿透到下层
            return true;
        }
        return false;
    }

    // ==================== 内部 ====================

    /**
     * 右对齐文本：频段 + 「余 N」。
     *
     * <p>
     * 只有服务端给出了 maxChannel 且 {@code ChannelInfo#p2pType} 是 ME 的频段才有频道数字
     * （见 {@link P2PChannelUsage#ofChannel}）；0000 未连接组、非 ME 频段、没有输入端可供取
     * 占用数字的频段都只有频段本身 —— 把「没有这个概念」渲染成「余 0」会让选频段的人误判。
     */
    private static String frequencyWithRemaining(ChannelInfo info) {
        P2PChannelUsage usage = P2PChannelUsage.ofChannel(info);
        if (!usage.available()) {
            return info.frequency();
        }
        return info.frequency() + " · "
                + TranslateHelper.translate(TranslateHelper.Keys.TREE_REMAINING,
                        String.valueOf(usage.remaining()));
    }

    /** 剩余频道数低于告警阈值时，右对齐文本换告警色，和树里的汇总列保持同一口径。 */
    private static boolean isLowChannel(ChannelInfo info) {
        P2PChannelUsage usage = P2PChannelUsage.ofChannel(info);
        return usage.available()
                && usage.remaining() < ModConfigs.getClientConfig().treeChannelWarningThreshold;
    }

    private static boolean containsType(ChannelInfo info, String type) {
        if (type == null) return true;
        if (info == null || info.p2pInfoList() == null) return false;
        for (P2PInfo p : info.p2pInfoList()) {
            if (p != null && type.equals(p.p2pType())) return true;
        }
        return false;
    }

    private static final class Row {
        String frequency;
        String alias;
        String type;
        String label;
        /** 右侧右对齐文本：频段，ME 频段再拼上「余 N」。null 表示没有右对齐文本。 */
        String rightText;
        /** 剩余频道数低于告警阈值，用它决定右对齐文本是否换成告警色。 */
        boolean lowChannels;
        boolean current;
        boolean isNewFrequency;
    }

    private List<Row> buildRows() {
        List<Row> rows = new ArrayList<>();
        for (ChannelInfo info : channels) {
            if ("0000".equals(info.frequency())) continue;
            // 只在同类型里挑：把 item P2P 绑到 ME 通道上没有意义。
            // 判定看“这个频段里有没有同类型设备”，不看 ChannelInfo 的“第一台设备类型”，
            // 否则混装频段会被整条漏掉或多算。
            if (source != null && !containsType(info, source.p2pType())) {
                continue;
            }
            Row row = new Row();
            row.frequency = info.frequency();
            row.type = source != null ? source.p2pType() : info.p2pType();
            row.alias = info.alias();
            String alias = info.alias();
            // 剩余频道数一律挂在右对齐的频段后面：有别名时左侧是别名、没有别名时左侧只报台数，
            // 两种情况下都能看到「余 N」。以前只有无别名时左侧才拼出「台数 + 剩余」，
            // 于是只要给频段起过别名，剩余频道数就整条消失 —— 这正是选频段时最需要的信息。
            row.label = alias != null && !alias.equals(info.frequency())
                    ? alias
                    : TranslateHelper.translate(TranslateHelper.Keys.TREE_SUMMARY_CHANNEL_PLAIN,
                            info.p2pCount());
            row.rightText = frequencyWithRemaining(info);
            row.lowChannels = isLowChannel(info);
            row.current = info.frequency().equals(targetFrequency);
            rows.add(row);
        }

        // 多选时“新建频段”没有意义：服务端只对当前那一个源设备生效
        if (sourceCount <= 1) {
            Row newRow = new Row();
            newRow.isNewFrequency = true;
            newRow.label = TranslateHelper.Pair.newFrequency();
            rows.add(newRow);
        }

        if (rows.size() == 1) {
            Row empty = new Row();
            empty.label = TranslateHelper.Pair.noChannel();
            rows.add(0, empty);
        }
        return rows;
    }

    private void drawCross(int x, int y, int color) {
        for (int i = 0; i < 5; i++) {
            GuiDraw.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            GuiDraw.fill(x + 4 - i, y + i, x + 5 - i, y + i + 1, color);
        }
    }

    private boolean isOver(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private String fit(String text, int maxWidth) {
        if (text == null) return "";
        if (GuiDraw.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        int budget = maxWidth - GuiDraw.width(ellipsis);
        if (budget <= 0) return "";
        StringBuilder sb = new StringBuilder();
        int acc = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            int cw = GuiDraw.width(ch);
            if (acc + cw > budget) break;
            sb.append(ch);
            acc += cw;
            i += Character.charCount(cp);
        }
        return sb + ellipsis;
    }
}
