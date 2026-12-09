package giaction.weapon;

import com.google.gson.JsonObject;
import giaction.GIAction;
import giaction.artifact.table.ArtifactBalance;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class EnhancementOre extends Item {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, GIAction.MOD_ID);
    private static final RegistryObject<RecipeSerializer<?>> SMITHING =
            RECIPES.register("enhancement_ore", OreRecipe.Serializer::new);
    private final int points;

    private EnhancementOre(int points) {
        super(new Properties());
        this.points = points;
    }

    public static void register(IEventBus bus) {
        ITEMS.register("enhancement_ore", () -> new EnhancementOre(10));
        ITEMS.register("fine_enhancement_ore", () -> new EnhancementOre(90));
        ITEMS.register("mystic_enhancement_ore", () -> new EnhancementOre(810));
        ITEMS.register(bus);
        RECIPES.register(bus);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player) {
            redeem(player, stack, this);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            ItemStack carried = player.containerMenu.getCarried();
            if (carried.getItem() instanceof EnhancementOre ore) {
                redeem(player, carried, ore);
            }
        }
    }

    private static void redeem(ServerPlayer player, ItemStack stack, EnhancementOre ore) {
        int redeemed = ArtifactBalance.redeemOre(player, ore.points, stack.getCount());
        if (redeemed > 0) {
            stack.shrink(redeemed);
            player.getInventory().setChanged();
        }
    }

    private record OreRecipe(ResourceLocation id, Ingredient material, ItemStack result) implements SmithingRecipe {
        @Override public boolean matches(Container slots, Level level) {
            return slots.getItem(0).isEmpty() && material.test(slots.getItem(1)) && material.test(slots.getItem(2));
        }
        @Override public ItemStack assemble(Container slots, RegistryAccess registry) { return result.copy(); }
        @Override public ItemStack getResultItem(RegistryAccess registry) { return result; }
        @Override public ResourceLocation getId() { return id; }
        @Override public RecipeSerializer<?> getSerializer() { return SMITHING.get(); }
        @Override public boolean isTemplateIngredient(ItemStack stack) { return false; }
        @Override public boolean isBaseIngredient(ItemStack stack) { return material.test(stack); }
        @Override public boolean isAdditionIngredient(ItemStack stack) { return material.test(stack); }
        @Override public boolean isSpecial() { return true; }

        private static final class Serializer implements RecipeSerializer<OreRecipe> {
            @Override
            public OreRecipe fromJson(ResourceLocation id, JsonObject json) {
                return new OreRecipe(id, Ingredient.fromJson(json.get("material")),
                        ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")));
            }

            @Override
            public OreRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return new OreRecipe(id, Ingredient.fromNetwork(buffer), buffer.readItem());
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, OreRecipe recipe) {
                recipe.material.toNetwork(buffer);
                buffer.writeItem(recipe.result);
            }
        }
    }
}
