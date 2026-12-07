package com.suntide_20210418.advancedmemorycard.client.renderer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.suntide_20210418.advancedmemorycard.config.ModConfigs;
import com.suntide_20210418.advancedmemorycard.utils.BlockPos;

import appeng.parts.BusCollisionHelper;
import appeng.parts.p2p.PartP2PTunnel;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class P2PRenderer {

    /** 描边线宽 */
    private static final float LINE_WIDTH = 5.0F;
    /** 基色向白色混合的比例：纯红/纯绿也能显得更亮。 */
    private static final float BRIGHTEN = 0.0F;
    /** 亮度脉冲周期（毫秒）：0.5 秒一档，50% / 100% 交替。 */
    private static final long PULSE_INTERVAL_MS = 500L;

    // 存储每个 P2P 部件的渲染开始时间和持续时间
    private final Map<PartP2PTunnel, RenderInfo> renderTimes = new WeakHashMap<>();

    private static P2PRenderer INSTANCE;

    private P2PRenderer() {
        INSTANCE = this;
    }

    /**
     * 渲染信息内部类
     */
    private static class RenderInfo {

        final long startTime;
        final long duration;
        final int color;

        RenderInfo(long startTime, long duration, int color) {
            this.startTime = startTime;
            this.duration = duration;
            this.color = color;
        }

        boolean isActive() {
            return System.currentTimeMillis() - startTime < duration;
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (INSTANCE != null) {
            INSTANCE.renderActiveP2Ps(event);
        }
    }

    /**
     * 触发 P2P 渲染，持续时间从客户端配置读取
     */
    public void triggerRender(PartP2PTunnel p2pPart, int color) {
        long durationMs = ModConfigs.getClientConfig().p2pHighlightDurationSec * 1000L;
        triggerRender(p2pPart, color, durationMs);
    }

    /**
     * 触发 P2P 渲染，指定持续时间
     */
    public void triggerRender(PartP2PTunnel p2pPart, int color, long durationMs) {
        if (p2pPart == null || isRendering(p2pPart)) return;
        renderTimes.put(p2pPart, new RenderInfo(System.currentTimeMillis(), durationMs, color));
    }

    public void clearRender(PartP2PTunnel p2pPart) {
        if (p2pPart == null || !renderTimes.containsKey(p2pPart)) return;
        renderTimes.remove(p2pPart);
    }

    public void clearAllRenders() {
        if (renderTimes.isEmpty()) return;
        renderTimes.clear();
    }

    /**
     * 主渲染方法 - 在 RenderWorldLastEvent 中调用
     */
    public void renderActiveP2Ps(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.renderViewEntity;
        if (view == null) return;

        double partialTicks = event.partialTicks;
        double interpX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double interpY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double interpZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        long currentTime = System.currentTimeMillis();

        Tessellator tessellator = Tessellator.instance;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) -interpX, (float) -interpY, (float) -interpZ);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(LINE_WIDTH);
        // 穿墙：高亮是「指路」用的，玩家看不到被墙挡住的那几条棱线就等于没画。
        // 关深度测试本身不阻止深度写入，mask 必须一起关，否则这 12 条棱线会把深度值写脏，
        // 影响其后同一帧内还在绘制的世界内容。
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);

        tessellator.startDrawing(GL11.GL_LINES);

        // 复制一份快照，避免遍历时 WeakHashMap 被其他线程修改导致 ConcurrentModificationException
        List<Map.Entry<PartP2PTunnel, RenderInfo>> entries = new ArrayList<>(renderTimes.entrySet());
        for (Map.Entry<PartP2PTunnel, RenderInfo> entry : entries) {
            PartP2PTunnel p2pPart = entry.getKey();
            RenderInfo info = entry.getValue();

            TileEntity te = p2pPart.getTile();
            if (p2pPart == null || te == null || te.isInvalid()) {
                renderTimes.remove(p2pPart);
                continue;
            }

            if (currentTime - info.startTime >= info.duration) {
                renderTimes.remove(p2pPart);
                continue;
            }

            // 全局时钟做脉冲：所有描边同步呼吸，重发高亮也不会重置相位。
            float brightness = ((currentTime / PULSE_INTERVAL_MS) & 1L) == 0L ? 1.0F : 0.5F;
            performRender(tessellator, p2pPart, info.color, brightness);
        }

        tessellator.draw();
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glPopMatrix();
    }

    /**
     * 实际的渲染实现
     */
    private void performRender(Tessellator tessellator, PartP2PTunnel p2pPart, int color, float brightness) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        BusCollisionHelper collisionHelper = new BusCollisionHelper(boxes, p2pPart.getSide(), null, false);
        p2pPart.getBoxes(collisionHelper);

        if (boxes.isEmpty()) return;

        TileEntity te = p2pPart.getTile();
        BlockPos p2pPos = new BlockPos(te.xCoord, te.yCoord, te.zCoord);

        // 先向白色混合提亮，再按 50% / 100% 脉冲缩放。
        float red = brighten(((color >> 16) & 0xFF) / 255.0F) * brightness;
        float green = brighten(((color >> 8) & 0xFF) / 255.0F) * brightness;
        float blue = brighten((color & 0xFF) / 255.0F) * brightness;

        for (AxisAlignedBB box : boxes) {
            AxisAlignedBB localBox = box.offset(p2pPos.getX(), p2pPos.getY(), p2pPos.getZ());
            drawBox(tessellator, localBox, red, green, blue);
        }
    }

    private static float brighten(float channel) {
        return channel + (1.0F - channel) * BRIGHTEN;
    }

    /**
     * 绘制一个 AABB 的 12 条棱线
     */
    private void drawBox(Tessellator tessellator, AxisAlignedBB box, float r, float g, float b) {
        double minX = box.minX, minY = box.minY, minZ = box.minZ;
        double maxX = box.maxX, maxY = box.maxY, maxZ = box.maxZ;

        tessellator.setColorOpaque_F(r, g, b);
        // 底边
        line(tessellator, minX, minY, minZ, maxX, minY, minZ);
        line(tessellator, maxX, minY, minZ, maxX, minY, maxZ);
        line(tessellator, maxX, minY, maxZ, minX, minY, maxZ);
        line(tessellator, minX, minY, maxZ, minX, minY, minZ);
        // 顶边
        line(tessellator, minX, maxY, minZ, maxX, maxY, minZ);
        line(tessellator, maxX, maxY, minZ, maxX, maxY, maxZ);
        line(tessellator, maxX, maxY, maxZ, minX, maxY, maxZ);
        line(tessellator, minX, maxY, maxZ, minX, maxY, minZ);
        // 竖边
        line(tessellator, minX, minY, minZ, minX, maxY, minZ);
        line(tessellator, maxX, minY, minZ, maxX, maxY, minZ);
        line(tessellator, maxX, minY, maxZ, maxX, maxY, maxZ);
        line(tessellator, minX, minY, maxZ, minX, maxY, maxZ);
    }

    private void line(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2, double z2) {
        tessellator.addVertex(x1, y1, z1);
        tessellator.addVertex(x2, y2, z2);
    }

    public boolean isRendering(PartP2PTunnel p2pPart) {
        RenderInfo info = renderTimes.get(p2pPart);
        return info != null && info.isActive();
    }

    public static P2PRenderer getInstance() {
        if (INSTANCE == null) {
            INSTANCE = new P2PRenderer();
        }
        return INSTANCE;
    }
}
