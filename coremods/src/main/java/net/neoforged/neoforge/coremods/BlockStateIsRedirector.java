package net.neoforged.neoforge.coremods;

import java.util.Set;
import net.neoforged.neoforgespi.transformation.ClassProcessor;
import net.neoforged.neoforgespi.transformation.ClassProcessorIds;
import net.neoforged.neoforgespi.transformation.ProcessorName;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * Rewrites {@code BlockState.is(Block)} calls to {@code BlockState.is(Object)} in the listed classes.
 * <p>
 * Paper overrides the generic {@code TypedInstance.is(T)} with a typed {@code is(Block)}, which javac then calls
 * directly, while vanilla bytecode calls the erased {@code is(Object)}. Mixins target the vanilla call, so this has to
 * run before Mixin; the simple processors all run after it. The erased method is the bridge to the typed one, so the
 * result is the same.
 */
public class BlockStateIsRedirector implements ClassProcessor {
    private static final String OWNER = "net/minecraft/world/level/block/state/BlockState";
    private static final String TYPED_DESCRIPTOR = "(Lnet/minecraft/world/level/block/Block;)Z";
    private static final String ERASED_DESCRIPTOR = "(Ljava/lang/Object;)Z";

    private static final Set<String> TARGETS = Set.of(
            "net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces$MineShaftCorridor",
            "net.minecraft.world.level.levelgen.structure.structures.RuinedPortalPiece");

    @Override
    public ProcessorName name() {
        return new ProcessorName("neoforge.coremods", "block_state_is_redirector");
    }

    @Override
    public Set<ProcessorName> runsBefore() {
        return Set.of(ClassProcessorIds.MIXIN);
    }

    @Override
    public OrderingHint orderingHint() {
        return OrderingHint.EARLY;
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
                if (node instanceof MethodInsnNode call
                        && call.getOpcode() == Opcodes.INVOKEVIRTUAL
                        && call.owner.equals(OWNER)
                        && call.name.equals("is")
                        && call.desc.equals(TYPED_DESCRIPTOR)) {
                    call.desc = ERASED_DESCRIPTOR;
                    changed = true;
                }
            }
        }
        return changed ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
    }
}
