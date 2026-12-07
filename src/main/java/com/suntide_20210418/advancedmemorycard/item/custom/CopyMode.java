package com.suntide_20210418.advancedmemorycard.item.custom;

import static com.suntide_20210418.advancedmemorycard.utils.AreaHelper.Area;
import static com.suntide_20210418.advancedmemorycard.utils.AreaHelper.calculateVolume;
import static com.suntide_20210418.advancedmemorycard.utils.TranslateHelper.CopyMode.*;
import static com.suntide_20210418.advancedmemorycard.utils.TranslateHelper.Tooltip.*;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.suntide_20210418.advancedmemorycard.AdvancedMemoryCardMod;
import com.suntide_20210418.advancedmemorycard.config.ModConfigs;
import com.suntide_20210418.advancedmemorycard.utils.BlockPos;
import com.suntide_20210418.advancedmemorycard.utils.SettingsApplier;
import com.suntide_20210418.advancedmemorycard.utils.TranslateHelper;

import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.items.tools.ToolMemoryCard;
import appeng.tile.AEBaseTile;

public class CopyMode extends CardMode {

    private static final String START_X = "start_x";
    private static final String START_Y = "start_y";
    private static final String START_Z = "start_z";
    private static final String END_X = "end_x";
    private static final String END_Y = "end_y";
    private static final String END_Z = "end_z";
    private static final String IS_COPYING = "is_copying";

    private BlockPos startPos;
    private BlockPos endPos;
    private boolean isCopying;

    public CopyMode() {}

    @Override
    protected CardMode load(NBTTagCompound tag) {
        if (tag.hasKey(START_X)) {
            startPos = new BlockPos(tag.getInteger(START_X), tag.getInteger(START_Y), tag.getInteger(START_Z));
        } else {
            startPos = null;
        }

        if (tag.hasKey(END_X)) {
            endPos = new BlockPos(tag.getInteger(END_X), tag.getInteger(END_Y), tag.getInteger(END_Z));
        } else {
            endPos = null;
        }

        isCopying = tag.getBoolean(IS_COPYING);
        return this;
    }

    @Override
    public NBTTagCompound save(NBTTagCompound tag) {
        NBTTagCompound data = super.save(tag);

        if (startPos != null) {
            data.setInteger(START_X, startPos.getX());
            data.setInteger(START_Y, startPos.getY());
            data.setInteger(START_Z, startPos.getZ());
        }
        if (endPos != null) {
            data.setInteger(END_X, endPos.getX());
            data.setInteger(END_Y, endPos.getY());
            data.setInteger(END_Z, endPos.getZ());
        }
        data.setBoolean(IS_COPYING, isCopying);
        return data;
    }

    public static int getMaxVolume() {
        return ModConfigs.getServerConfig().maxCopyVolume;
    }

    public BlockPos getStartPos() {
        return startPos;
    }

    public BlockPos getEndPos() {
        return endPos;
    }

    public void setEndPos(ItemStack stack, BlockPos endPos) {
        this.endPos = endPos;
        this.save(CardMode.getOrCreateRoot(stack));
    }

    public void setStartPos(ItemStack stack, BlockPos startPos) {
        this.startPos = startPos;
        this.save(CardMode.getOrCreateRoot(stack));
    }

    @Override
    public ItemStack onItemUse(World world, EntityPlayer player) {
        ItemStack stack = player.getHeldItem();
        if (this.isCopying) {
            ToolMemoryCard toolMemoryCard = (ToolMemoryCard) stack.getItem();
            NBTTagCompound data = toolMemoryCard.getData(stack);
            CopyOptions opts = CopyOptions.of(stack);

            if (opts.mask() == 0) {
                // 全不选时粘贴等于什么都不做，直接提示比"Pasted 0 blocks"清楚，且不消耗选区
                player.addChatMessage(TranslateHelper.chat(TranslateHelper.Keys.COPY_OPTIONS_EMPTY));
                return stack;
            }

            int applied = 0;
            int skipped = 0;

            if (startPos != null && endPos != null) {
                int minX = Math.min(startPos.getX(), endPos.getX());
                int minY = Math.min(startPos.getY(), endPos.getY());
                int minZ = Math.min(startPos.getZ(), endPos.getZ());
                int maxX = Math.max(startPos.getX(), endPos.getX());
                int maxY = Math.max(startPos.getY(), endPos.getY());
                int maxZ = Math.max(startPos.getZ(), endPos.getZ());
                for (int xi = minX; xi <= maxX; xi++) {
                    for (int yi = minY; yi <= maxY; yi++) {
                        for (int zi = minZ; zi <= maxZ; zi++) {
                            TileEntity blockEntity = world.getTileEntity(xi, yi, zi);
                            if (blockEntity instanceof AEBaseTile) {
                                // 1.7.10 的 for-each 不能直接遍历枚举值做 switch，用 if 分支记结果
                                switch (SettingsApplier.applyTile((AEBaseTile) blockEntity, data, opts)) {
                                    case APPLIED:
                                        applied++;
                                        break;
                                    case SKIPPED:
                                        skipped++;
                                        break;
                                    default:
                                        break;
                                }
                            }
                            if (blockEntity instanceof IPartHost) {
                                IPartHost partHost = (IPartHost) blockEntity;
                                for (ForgeDirection direction : ForgeDirection.values()) {
                                    IPart part = partHost.getPart(direction);
                                    if (part == null) {
                                        continue;
                                    }
                                    switch (SettingsApplier.applyPart(part, data, opts, player)) {
                                        case APPLIED:
                                            applied++;
                                            break;
                                        case SKIPPED:
                                            skipped++;
                                            break;
                                        default:
                                            break;
                                    }
                                }
                            }
                        }
                    }
                }
            }

            IChatComponent message = TranslateHelper.chat(TranslateHelper.Keys.COPY_MODE_COMPLETED, applied);
            if (skipped > 0) {
                // 追加片段同样只发 key：两条文案各自的占位符数量不同，拼成一句再翻译会错位。
                message.appendSibling(TranslateHelper.chat(TranslateHelper.Keys.COPY_OPTIONS_SKIPPED, skipped));
            }
            player.addChatMessage(message);
            this.isCopying = false;
            this.startPos = null;
            this.endPos = null;
            this.save(CardMode.getOrCreateRoot(stack));
        } else {
            player.addChatMessage(TranslateHelper.chat(TranslateHelper.Keys.COPY_MODE_FAILED));
            return stack;
        }
        return stack;
    }

    @Override
    public String getType() {
        return AdvancedMemoryCardMod.MOD_ID + ":copy";
    }

    public int getSelectionColor() {
        if (isCopying) {
            return ModConfigs.getClientConfig().copySelectionReady;
        } else if (endPos == null && startPos != null) {
            return ModConfigs.getClientConfig().copySelectionSecond;
        } else {
            return ModConfigs.getClientConfig().copySelectionFirst;
        }
    }

    public BlockPos getTargetedBlockPos(EntityPlayer player) {
        if (player == null) return null;
        MovingObjectPosition hitResult = player.rayTrace(5.0D, 1.0F);
        if (hitResult != null && hitResult.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            return new BlockPos(hitResult.blockX, hitResult.blockY, hitResult.blockZ);
        }
        return null;
    }

    @Override
    public String getNameKey() {
        return TranslateHelper.Keys.COPY_MODE_SHOW;
    }

    @Override
    protected String getDescription() {
        if (startPos == null) {
            return copyInfo();
        } else if (endPos == null) {
            return copyInfo() + copyFirstPos(startPos.toString());
        } else {
            return copyInfo() + copyFirstPos(startPos.toString()) + copySecondPos(endPos.toString()) + copyReady();
        }
    }

    public void clearPos(ItemStack stack) {
        startPos = null;
        endPos = null;
        isCopying = false;
        this.save(CardMode.getOrCreateRoot(stack));
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player != null) {
            if (startPos == null) {
                startPos = new BlockPos(x, y, z);
                this.save(CardMode.getOrCreateRoot(stack));
                player.addChatMessage(
                    TranslateHelper.chat(TranslateHelper.Keys.COPY_MODE_FIRST_POS_MARKED, startPos.toString()));
            } else {
                endPos = new BlockPos(x, y, z);
                long currentVolume = calculateVolume(startPos, endPos);
                int maxVolume = getMaxVolume();
                if (currentVolume > maxVolume) {
                    player.addChatMessage(
                        TranslateHelper.chat(TranslateHelper.Keys.COPY_MODE_TOO_LARGE, currentVolume, maxVolume));
                    this.startPos = null;
                    this.endPos = null;
                    this.save(CardMode.getOrCreateRoot(stack));
                    return false;
                }
                isCopying = true;
                this.save(CardMode.getOrCreateRoot(stack));
                int[] area = Area(startPos, endPos);
                player.addChatMessage(
                    TranslateHelper.chat(
                        TranslateHelper.Keys.COPY_MODE_SECOND_POS_MARKED,
                        endPos.toString(),
                        area[0],
                        area[1],
                        area[2]));
            }
        }
        return true;
    }
}
