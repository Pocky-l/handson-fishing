package com.pockyl.handson_fishing.client.journal;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.Map;

/**
 * The journal's item model, a picture in slots and the book everywhere else, that also says how the book is held: a model of several
 * perspectives answers with no transforms at all, and the journal's flight out of the hand starts from them.
 */
public final class JournalModel extends BakedModelWrapper<BakedModel> {
    /** The book itself, for its transforms. */
    public static final ResourceLocation BOOK = HandsOnFishing.id("item/angler_journal_3d");

    private final ItemTransforms transforms;
    private final ItemOverrides overrides;

    private JournalModel(BakedModel model, ItemTransforms transforms, boolean choosing) {
        super(model);
        this.transforms = transforms;
        this.overrides = !choosing ? ItemOverrides.EMPTY : new ItemOverrides() {
            private BakedModel chosen;
            private BakedModel wrapped;

            @Override
            public BakedModel resolve(BakedModel self, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                BakedModel other = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                if (other == null || other == originalModel) {
                    return self;
                }
                if (other != chosen) {
                    chosen = other;
                    wrapped = new JournalModel(other, transforms, false);
                }
                return wrapped;
            }
        };
    }

    /** Puts it in place of the journal's baked model; without the book's own model that one stays as it is. */
    public static void replace(Map<ModelResourceLocation, BakedModel> models) {
        ModelResourceLocation key = new ModelResourceLocation(FishingItems.JOURNAL.getId(), "inventory");
        BakedModel own = models.get(key);
        BakedModel book = models.get(ModelResourceLocation.standalone(BOOK));
        if (own != null && book != null) {
            models.put(key, new JournalModel(own, book.getTransforms(), true));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemTransforms getTransforms() {
        return transforms;
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }
}
