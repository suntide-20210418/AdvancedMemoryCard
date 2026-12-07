package com.suntide_20210418.advancedmemorycard.client.gui;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * P2P 类型 → 显示名。
 *
 * <p><b>本版实际传入的不是物品注册路径。</b>1.12.2 的 {@code P2PManager.getP2PType}
 * 取部件类名去掉 {@code PartP2PTunnel} 前缀，得到 {@code "ME"} / {@code "Item"} /
 * {@code "Fluids"} 这类短标识。所以下面的 {@code ae2:<path>} 解析对 AE2 自己的部件
 * 一律查不到，会退回原始标识原样显示。想让它变成「ME P2P 隧道」这种译名，
 * 得先让 {@code getP2PType} 返回真正的物品 id（那是 1.20.1 / 1.21.1 的口径），
 * 不能只改这里 —— 分组键、详情面板索引都跟着这个字符串走。
 *
 * <p>用物品的 translation key 而不是把中文写死，这样语言切换、以及 AE2 自己改译名
 * 都能自动跟上。查不到的（第三方模组的 P2P 部件只给了 path，没有 namespace）
 * 退回原始字符串 —— 至少不会显示成空白。
 *
 * <p>1.12.2 的 {@code I18n} 没有 canTranslate/exists：未注册的 key 经 {@code format}
 * 会原样返回，所以用「翻译结果等于 key 本身」判定译名是否存在，缓存里直接存译文。
 */
public final class P2PTypeNames {

    /** typePath → 已解析的显示文本；空串表示解析失败（显示原始 path）。 */
    private static final Map<String, String> CACHE = new HashMap<>();

    private P2PTypeNames() {}

    public static String string(String typePath) {
        if (typePath == null || typePath.isEmpty()) {
            return "—";
        }
        String resolved = CACHE.get(typePath);
        if (resolved == null) {
            resolved = resolve(typePath);
            CACHE.put(typePath, resolved);
        }
        return resolved.isEmpty() ? typePath : resolved;
    }

    /** 解析显示文本；查不到物品或译名时返回空串。 */
    private static String resolve(String typePath) {
        ResourceLocation id = new ResourceLocation("ae2", typePath);
        Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null) {
            return "";
        }
        String key = item.getUnlocalizedName() + ".name";
        String translated = I18n.format(key);
        // 有物品但没译名时，I18n 会把 key 原样返回 —— 那宁可显示原始 path，
        // 也不要把 "item.ae2.xxx" 这种键名画上去
        return translated.equals(key) ? "" : translated;
    }
}
