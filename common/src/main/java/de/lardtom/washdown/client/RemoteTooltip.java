package de.lardtom.washdown.client;

import de.lardtom.washdown.remote.RemoteBond;
import de.lardtom.washdown.remote.RemoteItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

public final class RemoteTooltip {
    public static final String PROPWASH_UNBOUND = "propwash.help.status.unbound";

    private RemoteTooltip() {
    }

    public static void append(ItemStack stack, List<Component> lines) {
        Optional<RemoteBond> bond = RemoteItems.bond(stack);
        if (bond.isEmpty()) {
            return;
        }
        Component line = line(bond.get());
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getContents() instanceof TranslatableContents contents && PROPWASH_UNBOUND.equals(contents.getKey())) {
                lines.set(i, line);
                return;
            }
        }
        lines.add(Math.min(1, lines.size()), line);
    }

    public static Component line(RemoteBond bond) {
        MutableComponent name = Component.literal(bond.label()).withStyle(ChatFormatting.WHITE);
        return Component.translatable("washdown.remote.tooltip", name).withStyle(ChatFormatting.AQUA);
    }
}
