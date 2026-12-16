package net.neoforged.neoforge.coremods;

import java.util.Set;
import net.neoforged.neoforgespi.transformation.ClassProcessor;
import net.neoforged.neoforgespi.transformation.ProcessorName;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.FieldInsnNode;

/**
 * Lets the listed mod classes read {@code ItemEnchantments.enchantments}.
 * <p>
 * Paper declares the field as a sorted {@code Object2IntAVLTreeMap}, vanilla as an {@code Object2IntOpenHashMap}. Field
 * references include the type, so mods compiled against vanilla fail with a {@code NoSuchFieldError}. The listed classes
 * only use the value as a {@code Map}, which both types are.
 */
public class ItemEnchantmentsFieldRedirector implements ClassProcessor {
    private static final String OWNER = "net/minecraft/world/item/enchantment/ItemEnchantments";
    private static final String VANILLA_DESCRIPTOR = "Lit/unimi/dsi/fastutil/objects/Object2IntOpenHashMap;";
    private static final String PAPER_DESCRIPTOR = "Lit/unimi/dsi/fastutil/objects/Object2IntAVLTreeMap;";

    private static final Set<String> TARGETS = Set.of(
            "com.yanny.ali.plugin.server.DataComponentTooltipUtils");

    @Override
    public ProcessorName name() {
        return new ProcessorName("neoforge.coremods", "item_enchantments_field_redirector");
    }

    @Override
    public boolean handlesClass(SelectionContext context) {
        return TARGETS.contains(context.type().getClassName());
    }

    @Override
    public ComputeFlags processClass(TransformationContext context) {
        boolean changed = false;
        for (var method : context.node().methods) {
            for (var node : method.instructions) {
                if (node instanceof FieldInsnNode access
                        && access.getOpcode() == Opcodes.GETFIELD
                        && access.owner.equals(OWNER)
                        && access.name.equals("enchantments")
                        && access.desc.equals(VANILLA_DESCRIPTOR)) {
                    access.desc = PAPER_DESCRIPTOR;
                    changed = true;
                }
            }
        }
        return changed ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
    }
}
