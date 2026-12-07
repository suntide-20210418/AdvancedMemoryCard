package com.suntide_20210418.advancedmemorycard.p2p;

/**
 * 频道占用（used / max）。
 *
 * <p>
 * 来源是 AE2 的 {@code PartP2PTunnelME#getProxy()} 外部节点：只有 ME P2P 会真正
 * 占用频道数，其它类型（物品 / 流体 / 能量 / 红石 / 光）在 {@code updateItemInfo} 里
 * 恒为 0。所以这里的每个工厂方法都先判类型，非 ME 一律返回 {@link #NONE}——
 * 以前树里给非 ME 频段显示「余 0」，那是把「没有这个概念」渲染成了「剩余为零」。
 *
 * <p>
 * 1.7.10 / Java 8 没有 record，这里用不可变类承载同一语义；码表与工厂方法
 * 与 1.21.1 的同名 record 一一对应。
 */
public final class P2PChannelUsage {

    public static final P2PChannelUsage NONE = new P2PChannelUsage(0, 0);

    /**
     * ME 隧道的类型标识。
     *
     * <p>
     * 1.12.2 的 {@code P2PManager.getP2PType} 取的是部件类名去掉 {@code PartP2PTunnel} 前缀，
     * 所以这里必须是 {@code "ME"}。从 1.21.1 移植本类时照抄了那边的物品注册路径
     * {@code "me_p2p_tunnel"}，两者永远不相等 —— 结果是 {@link #ofChannel} 恒返回
     * {@link #NONE}，树里与配对条下拉的剩余频道数全部消失，而设备行（走
     * {@link P2PInfo#isMEP2P()}）照常显示。1.7.10 副本里这个常量一直是 {@code "ME"}。
     */
    public static final String ME_TYPE = "ME";

    public final int used;
    public final int max;

    private P2PChannelUsage(int used, int max) {
        this.used = used;
        this.max = max;
    }

    public static P2PChannelUsage of(int used, int max) {
        return new P2PChannelUsage(Math.max(0, used), Math.max(0, max));
    }

    public boolean available() {
        return max > 0;
    }

    /** 访问器：基准 record 的 used()/max() 语义，控件代码可以原样移植。 */
    public int used() {
        return used;
    }

    public int max() {
        return max;
    }

    public int remaining() {
        return Math.max(0, max - used);
    }

    /**
     * 单台 ME 设备在它外部网络上的占用。
     *
     * <p>
     * 输入端与输出端都算：外部节点对输出端指向下游网络、对输入端指向上游网络，
     * 两者都是真实存在的「该侧网络用了多少频道」。注意输入端的数字反映的是上游那条网络。
     */
    public static P2PChannelUsage ofDevice(P2PInfo info) {
        if (info == null || !info.isMEP2P() || info.maxChannel() <= 0) {
            return NONE;
        }
        return of(info.channel(), info.maxChannel());
    }

    /**
     * 整条频段的占用（输入端口径：这条隧道从上游拿到了多少频道）。
     *
     * <p>
     * 0000 是「未连接」分组，不是真实频段；给它算占用只会让人更困惑。
     */
    public static P2PChannelUsage ofChannel(ChannelInfo channel) {
        // 判定用「频段里有没有 ME 设备」，而不是 ChannelInfo#p2pType：后者只是该频段第一台
        // 设备的类型，而 AE2 里两条不同类的 P2P 可以共用同一个频段号互不相通，
        // 于是 ME 的那一对可能排在后面，按首台类型判会把整条频段的频道数判成「没有」。
        if (channel == null || "0000".equals(channel.frequency())
            || !isMeChannel(channel)
            || channel.maxChannel() <= 0) {
            return NONE;
        }
        int max = channel.maxChannel();
        int used = Math.max(0, max - channel.channelRemaining());
        return of(used, max);
    }

    /**
     * 列表 / 检查器里「这一行该显示什么数字」。
     *
     * <p>
     * 输入端就是它自己外部网络的那一对数字。输出端分母换成「这条频段还能给它多少」：
     * {@code 总数 = 输入剩余 + 本输出已用}，分子仍然是本输出自己的已用。
     *
     * @param channel 该设备所在频段（用于取输入端那一对数字），可为 null
     */
    public static P2PChannelUsage ofRow(P2PInfo device, ChannelInfo channel) {
        P2PChannelUsage own = ofDevice(device);
        if (!own.available()) {
            return NONE;
        }
        if (!device.isOutput()) {
            return own;
        }
        P2PChannelUsage input = ofChannel(channel);
        if (!input.available()) {
            return own;
        }
        int total = Math.max(0, input.remaining()) + own.used;
        return total > 0 ? of(own.used, total) : own;
    }

    public static boolean isMe(String p2pType) {
        return ME_TYPE.equals(p2pType);
    }

    /** 频段里只要有一台 ME 设备就算 ME 频段（同频段可能混装不同类型）。 */
    public static boolean isMeChannel(ChannelInfo channel) {
        if (channel == null || channel.p2pInfoList() == null) {
            return false;
        }
        for (P2PInfo p : channel.p2pInfoList()) {
            if (p != null && p.isMEP2P()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 一个类型下「所有输出设备」的合计占用 —— 这是汇总列挂在类型行上的那一个。
     *
     * <p>
     * 频段 0000 的未绑定设备不参与：它们不属于任何通道，混进合计只会把
     * 一个和「这条通道占了多少」无关的数字加进来。
     */
    public static P2PChannelUsage ofType(P2PTypeInfo type) {
        if (type == null || !isMe(type.p2pType()) || type.p2pInfoList() == null) {
            return NONE;
        }
        int used = 0;
        int max = 0;
        for (P2PInfo p : type.p2pInfoList()) {
            if (p == null || !p.isOutput() || !p.isMEP2P() || "0000".equals(p.frequency())) {
                continue;
            }
            used += Math.max(0, p.channel());
            max += Math.max(0, p.maxChannel());
        }
        return max > 0 ? of(used, max) : NONE;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof P2PChannelUsage)) return false;
        P2PChannelUsage that = (P2PChannelUsage) o;
        return used == that.used && max == that.max;
    }

    @Override
    public int hashCode() {
        return used * 31 + max;
    }

    @Override
    public String toString() {
        return used + "/" + max;
    }
}
