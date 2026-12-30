package dev.sanctuaryorbs;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.extensibility.*;
import org.spongepowered.asm.util.Annotations;
import dev.sanctuaryorbs.core.CaxtonChromaCompat;

/**
 * Optional compatibility with handlers added by another Mixin, after normal injection completes.
 */
public final class LusMixinPlugin implements IMixinConfigPlugin {
    private static final String BUTTON_MIXIN =
            "com.panda.inventorybuttons.mixin.client.MixinHandledScreen";
    private static final String RENDER =
            "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
    private static final String CLICK =
            "(Lnet/minecraft/client/input/MouseButtonEvent;ZLorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (!mixin.equals("dev.sanctuaryorbs.mixin.AbstractContainerScreenMixin")) return;
        int guarded = 0;
        boolean found = false;
        for (var method : node.methods) {
            var merged =
                    Annotations.getVisible(
                            method, org.spongepowered.asm.mixin.transformer.meta.MixinMerged.class);
            if (merged == null || !BUTTON_MIXIN.equals(Annotations.getValue(merged, "mixin")))
                continue;
            found = true;
            if (!(method.name.endsWith("$renderInvButtons") && method.desc.equals(RENDER)
                    || method.name.endsWith("$onMouseClicked") && method.desc.equals(CLICK)))
                continue;
            // Handler names contain a generated UID. Match their source annotation and signature,
            // then skip only the optional button handler, never the container or item tooltip
            // chain.
            var resume = new LabelNode();
            var guard = new InsnList();
            guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
            guard.add(
                    new MethodInsnNode(
                            Opcodes.INVOKESTATIC,
                            "dev/sanctuaryorbs/storage/StorageOverlay",
                            "owns",
                            "(Lnet/minecraft/client/gui/screens/Screen;)Z",
                            false));
            guard.add(new JumpInsnNode(Opcodes.IFEQ, resume));
            guard.add(new InsnNode(Opcodes.RETURN));
            guard.add(resume);
            method.instructions.insert(guard);
            guarded++;
        }
        if (found && guarded != 2)
            org.slf4j.LoggerFactory.getLogger("lus-storage")
                    .warn(
                            "Inventory Buttons compatibility matched {}/2 handlers; installed API"
                                + " differs",
                            guarded);
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.equals("dev.sanctuaryorbs.mixin.GuiRendererCaxtonMixin"))
            return CaxtonChromaCompat.active();
        if (mixin.equals("dev.sanctuaryorbs.mixin.FrontendRenderPassMixin"))
            return CaxtonChromaCompat.caxtonLoaded();
        return true;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
