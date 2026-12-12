package giaction.client;

import giaction.interaction.InteractionNetwork;
import giaction.interaction.InteractionTargets;
import net.minecraft.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ActionInteractionList {
    static final int PAGE_SIZE = 5;
    private static final long ANIMATION_MS = 180;
    private final Map<Object, Row> rows = new LinkedHashMap<>();
    private final List<Object> order = new ArrayList<>();
    private final Map<Integer, PendingUse> pendingUses = new HashMap<>();
    private int nextUse;
    private int selected;
    private int pageStart;

    void scan(LocalPlayer player) {
        long now = Util.getMillis();
        var level = player.level();
        BlockPos center = player.blockPosition();
        Map<Object, Target> found = new HashMap<>();
        for (BlockPos candidate : BlockPos.betweenClosed(center.offset(-2, -3, -2), center.offset(2, 3, 2))) {
            if (!InteractionTargets.block(level, candidate)) {
                continue;
            }
            BlockPos pos = candidate.immutable();
            var parts = InteractionTargets.parts(level, pos);
            BlockPos key = parts.stream().min(BlockPos::compareTo).orElseThrow();
            Target existing = found.get(key);
            if (existing == null || distance(player, pos) < distance(player, existing.pos())) {
                var block = level.getBlockState(pos).getBlock();
                Component name = level.getBlockEntity(pos) instanceof Nameable named && named.hasCustomName()
                        ? named.getDisplayName()
                        : parts.size() == 2 && block instanceof ChestBlock
                                ? Component.translatable("container.chestDouble") : block.getName();
                found.put(key, new Target(pos, parts, null, name, new ItemStack(block),
                        BuiltInRegistries.BLOCK.getKey(block)));
            }
        }
        for (Entity entity : level.getEntities(player, InteractionTargets.area(player),
                entity -> InteractionTargets.entity(player, entity))) {
            ItemStack icon = entity.getPickResult();
            found.put(entity.getUUID(), new Target(null, List.of(), entity, entity.getDisplayName(),
                    icon == null ? ItemStack.EMPTY : icon, null));
        }
        Object keep = selectedKey();
        order.removeIf(key -> !found.containsKey(key));
        found.entrySet().stream().filter(entry -> !order.contains(entry.getKey()))
                .sorted(Comparator.<Map.Entry<Object, Target>>comparingDouble(entry -> entry.getValue().distance(player))
                        .thenComparing(entry -> entry.getKey().toString()))
                .map(Map.Entry::getKey).forEach(order::add);
        found.forEach((key, target) -> rows.computeIfAbsent(key, ignored -> new Row()).target = target);
        selected = keep != null && found.containsKey(keep) ? order.indexOf(keep)
                : Mth.clamp(selected, 0, Math.max(0, order.size() - 1));
        updateRows(now);
    }

    boolean scroll(double delta) {
        if (order.size() < 2 || delta == 0) {
            return false;
        }
        int steps = (int) Math.max(1, Math.abs(delta));
        selected = Mth.clamp(selected + (delta < 0 ? steps : -steps), 0, order.size() - 1);
        updateRows(Util.getMillis());
        return true;
    }

    Target selected() {
        Row row = rows.get(selectedKey());
        return row == null ? null : row.target;
    }

    private Object selectedKey() {
        return order.isEmpty() ? null : order.get(selected);
    }

    void use() {
        Object key = selectedKey();
        Row row = rows.get(key);
        if (row == null || pendingUses.values().stream().anyMatch(request -> request.key().equals(key))) {
            return;
        }
        int id = ++nextUse;
        Target target = row.target;
        pendingUses.put(id, new PendingUse(key, ClientSettings.keepInteractionOrder(target.blockId())));
        if (target.entity() == null) {
            InteractionNetwork.use(id, target.pos());
        } else {
            InteractionNetwork.use(id, target.entity().getId());
        }
    }

    void receiveUse(int requestId, boolean completed) {
        PendingUse request = pendingUses.remove(requestId);
        if (!completed || request == null || request.keepOrder()) {
            return;
        }
        Object used = request.key();
        Object keep = selectedKey();
        if (order.remove(used)) {
            order.add(used);
            selected = used.equals(keep) ? Math.min(selected, order.size() - 1) : order.indexOf(keep);
            updateRows(Util.getMillis());
        }
    }

    void clear() {
        order.clear();
        rows.clear();
        pendingUses.clear();
        selected = 0;
        pageStart = 0;
    }

    int size() {
        return order.size();
    }

    Map<Object, Row> rows() {
        return rows;
    }

    boolean isSelected(Object key) {
        return key.equals(selectedKey());
    }

    private void updateRows(long now) {
        pageStart = Mth.clamp(pageStart, 0, Math.max(0, order.size() - PAGE_SIZE));
        if (selected < pageStart) {
            pageStart = selected;
        } else if (selected >= pageStart + PAGE_SIZE) {
            pageStart = selected - PAGE_SIZE + 1;
        }
        rows.forEach((key, row) -> {
            int index = order.indexOf(key);
            if (index >= 0) {
                int offset = index - pageStart;
                boolean visible = offset >= 0 && offset < PAGE_SIZE;
                row.animate(Mth.clamp(offset, -1, PAGE_SIZE), visible, now);
            } else if (row.toAlpha != 0) {
                row.animate(row.toY, false, now);
            }
        });
        rows.entrySet().removeIf(entry -> entry.getValue().alpha(now) == 0
                && !order.contains(entry.getKey()));
    }

    private static double distance(LocalPlayer player, BlockPos pos) {
        return player.distanceToSqr(Vec3.atCenterOf(pos));
    }

    private record PendingUse(Object key, boolean keepOrder) {}

    record Target(BlockPos pos, List<BlockPos> parts, Entity entity, Component name, ItemStack icon,
                  ResourceLocation blockId) {
        double distance(LocalPlayer player) {
            return entity == null ? ActionInteractionList.distance(player, pos) : player.distanceToSqr(entity);
        }
    }

    static final class Row {
        private Target target;
        private double fromY;
        private double toY;
        private double fromAlpha;
        private double toAlpha;
        private long start;
        private boolean initialized;

        Target target() {
            return target;
        }

        private void animate(double y, boolean visible, long now) {
            double alpha = visible ? 1 : 0;
            if (initialized && y == toY && alpha == toAlpha) {
                return;
            }
            fromY = initialized ? y(now) : y + 0.35;
            fromAlpha = initialized ? alpha(now) : 0;
            toY = y;
            toAlpha = alpha;
            start = now;
            initialized = true;
        }

        double y(long now) {
            return Mth.lerp(progress(now), fromY, toY);
        }

        double alpha(long now) {
            return Mth.lerp(progress(now), fromAlpha, toAlpha);
        }

        private double progress(long now) {
            double t = Mth.clamp((now - start) / (double) ANIMATION_MS, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }
}
