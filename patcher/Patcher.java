import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

/**
 * Surgical bytecode patches for Tectonic Layers 2.0.1 (see TLPerf for the helpers).
 * Usage: java Patcher <classesDir>
 */
public class Patcher implements Opcodes {
    static final String PERF = "com/leandro/tectoniclayers/TLPerf";
    static final String MOD = "com/leandro/tectoniclayers/TectonicLayersMod";
    static final String STORE = "com/leandro/tectoniclayers/stack/StackConfigStore";
    static final String SHIFTED = "com/leandro/tectoniclayers/worldgen/ShiftedWorldGenLevel";
    static int changes = 0;

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);

        patch(root, MOD, cn -> {
            delegateStatic(cn, "bands", "()Ljava/util/List;", "bands$tlperfUncached", m -> {
                m.visitMethodInsn(INVOKESTATIC, MOD, "activeStackedLayout", "()L" + MOD + "$StackedLayout;", false);
                m.visitFieldInsn(GETSTATIC, MOD, "activeStackConfig", "L" + STORE + "$StackConfigData;");
                m.visitFieldInsn(GETSTATIC, MOD, "currentServer", "Lnet/minecraft/server/MinecraftServer;");
                m.visitMethodInsn(INVOKESTATIC, PERF, "bands", "(Ljava/lang/Object;Ljava/lang/Object;Lnet/minecraft/server/MinecraftServer;)Ljava/util/List;", false);
                m.visitInsn(ARETURN);
                return new int[]{3, 0};
            });
            delegateStatic(cn, "getDimensionKeyForStem", "(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/resources/ResourceKey;",
                "getDimensionKeyForStem$tlperfUncached", m -> {
                    m.visitVarInsn(ALOAD, 0);
                    m.visitMethodInsn(INVOKESTATIC, PERF, "dimensionKeyForStem", "(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/resources/ResourceKey;", false);
                    m.visitInsn(ARETURN);
                    return new int[]{1, 1};
                });
        });

        patch(root, STORE, cn -> {
            String dataDesc = "L" + STORE + "$StackConfigData;";
            for (String name : new String[]{"stemAboveOverworldOrNull", "stemBelowOverworldOrNull"}) {
                delegateStatic(cn, name, "(" + dataDesc + ")Lnet/minecraft/resources/ResourceKey;", name + "$tlperfUncached", m -> {
                    m.visitVarInsn(ALOAD, 0);
                    m.visitMethodInsn(INVOKESTATIC, PERF, name, "(" + dataDesc + ")Lnet/minecraft/resources/ResourceKey;", false);
                    m.visitInsn(ARETURN);
                    return new int[]{1, 1};
                });
            }
            delegateStatic(cn, "containsStem", "(" + dataDesc + "Lnet/minecraft/resources/ResourceKey;)Z", "containsStem$tlperfOrig", m -> {
                m.visitVarInsn(ALOAD, 0);
                m.visitVarInsn(ALOAD, 1);
                m.visitMethodInsn(INVOKESTATIC, PERF, "containsStem", "(" + dataDesc + "Lnet/minecraft/resources/ResourceKey;)Z", false);
                m.visitInsn(IRETURN);
                return new int[]{2, 2};
            });
        });

        patch(root, SHIFTED, cn -> {
            String typesDesc = "Lnet/minecraft/world/level/levelgen/Heightmap$Types;";
            delegateVirtual(cn, "getHeight", "(" + typesDesc + "II)I", "getHeight$tlperfOrig", m -> {
                m.visitVarInsn(ALOAD, 0);
                m.visitVarInsn(ALOAD, 1);
                m.visitVarInsn(ILOAD, 2);
                m.visitVarInsn(ILOAD, 3);
                m.visitMethodInsn(INVOKESTATIC, PERF, "shiftedHeight", "(L" + SHIFTED + ";" + typesDesc + "II)I", false);
                m.visitInsn(IRETURN);
                return new int[]{4, 4};
            });
            ctorToFactory(cn, "net/minecraft/world/level/biome/BiomeManager",
                "(Lnet/minecraft/world/level/biome/BiomeManager$NoiseBiomeSource;J)V", "biomeManager");
        });

        for (String mixin : new String[]{
            "com/leandro/tectoniclayers/mixin/NoiseChunkGeneratorMixin",
            "com/leandro/tectoniclayers/mixin/ChunkGeneratorDecorationMixin"}) {
            patch(root, mixin, cn -> {
                redirectStatic(cn, "net/minecraft/world/level/levelgen/RandomState", "create",
                    "(Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/core/HolderGetter;J)Lnet/minecraft/world/level/levelgen/RandomState;",
                    "randomState");
                ctorToFactory(cn, "net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator",
                    "(Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/core/Holder;)V", "noiseGenerator");
                ctorToFactory(cn, "net/minecraft/world/level/biome/BiomeManager",
                    "(Lnet/minecraft/world/level/biome/BiomeManager$NoiseBiomeSource;J)V", "biomeManager");
            });
        }

        System.out.println("total changes: " + changes);
    }

    interface Body { int[] emit(MethodVisitor m); }
    interface Edit { void apply(ClassNode cn) throws Exception; }

    static void patch(Path root, String internalName, Edit edit) throws Exception {
        Path file = root.resolve(internalName + ".class");
        ClassNode cn = new ClassNode();
        new ClassReader(Files.readAllBytes(file)).accept(cn, 0);
        edit.apply(cn);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        Files.write(file, cw.toByteArray());
        System.out.println("patched " + internalName);
    }

    static MethodNode find(ClassNode cn, String name, String desc) {
        for (MethodNode m : cn.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        throw new IllegalStateException("missing " + cn.name + "." + name + desc);
    }

    static void delegateStatic(ClassNode cn, String name, String desc, String newName, Body body) {
        delegate(cn, name, desc, newName, body, true);
    }

    static void delegateVirtual(ClassNode cn, String name, String desc, String newName, Body body) {
        delegate(cn, name, desc, newName, body, false);
    }

    static void delegate(ClassNode cn, String name, String desc, String newName, Body body, boolean isStatic) {
        MethodNode orig = find(cn, name, desc);
        if (((orig.access & ACC_STATIC) != 0) != isStatic) throw new IllegalStateException("static mismatch " + name);
        orig.name = newName;
        orig.access = (orig.access & ~(ACC_PRIVATE | ACC_PROTECTED)) | ACC_PUBLIC;
        orig.access &= ~ACC_SYNTHETIC;
        MethodNode m = new MethodNode(ACC_PUBLIC | (isStatic ? ACC_STATIC : 0), name, desc, orig.signature, null);
        m.visitCode();
        int[] maxs = body.emit(m);
        m.visitMaxs(maxs[0], maxs[1]);
        m.visitEnd();
        cn.methods.add(m);
        changes++;
        System.out.println("  " + name + desc + " -> delegates (original kept as " + newName + ")");
    }

    static void redirectStatic(ClassNode cn, String owner, String name, String desc, String newName) {
        int n = 0;
        for (MethodNode m : cn.methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.owner.equals(owner) && mi.name.equals(name) && mi.desc.equals(desc)) {
                    mi.owner = PERF;
                    mi.name = newName;
                    mi.itf = false;
                    n++;
                }
            }
        }
        changes += n;
        System.out.println("  " + owner + "." + name + " -> TLPerf." + newName + " x" + n);
    }

    static void ctorToFactory(ClassNode cn, String owner, String ctorDesc, String factory) throws AnalyzerException {
        int n = 0;
        for (MethodNode m : cn.methods) {
            List<MethodInsnNode> targets = new ArrayList<>();
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESPECIAL && mi.owner.equals(owner) && mi.name.equals("<init>") && mi.desc.equals(ctorDesc)) {
                    targets.add(mi);
                }
            }
            if (targets.isEmpty()) continue;
            Frame<SourceValue>[] frames = new Analyzer<>(new SourceInterpreter()).analyze(cn.name, m);
            List<AbstractInsnNode[]> plan = new ArrayList<>();
            for (MethodInsnNode mi : targets) {
                Frame<SourceValue> f = frames[m.instructions.indexOf(mi)];
                int argSlots = Type.getArgumentTypes(ctorDesc).length;
                SourceValue receiver = f.getStack(f.getStackSize() - argSlots - 1);
                if (receiver.insns.size() != 1) throw new IllegalStateException("ambiguous receiver in " + m.name);
                AbstractInsnNode dup = receiver.insns.iterator().next();
                if (dup.getOpcode() != DUP) throw new IllegalStateException("receiver not DUP in " + m.name);
                Frame<SourceValue> fd = frames[m.instructions.indexOf(dup)];
                SourceValue newVal = fd.getStack(fd.getStackSize() - 1);
                AbstractInsnNode newInsn = newVal.insns.iterator().next();
                if (newVal.insns.size() != 1 || newInsn.getOpcode() != NEW || !((TypeInsnNode)newInsn).desc.equals(owner)) {
                    throw new IllegalStateException("NEW not found in " + m.name);
                }
                if (newInsn.getNext() != dup) throw new IllegalStateException("NEW/DUP not adjacent in " + m.name);
                for (AbstractInsnNode p = dup; p != mi; p = p.getNext()) {
                    if (p instanceof FrameNode) throw new IllegalStateException("frame between NEW and <init> in " + m.name);
                }
                plan.add(new AbstractInsnNode[]{newInsn, dup, mi});
            }
            for (AbstractInsnNode[] p : plan) {
                m.instructions.remove(p[0]);
                m.instructions.remove(p[1]);
                MethodInsnNode mi = (MethodInsnNode)p[2];
                String factoryDesc = ctorDesc.substring(0, ctorDesc.lastIndexOf(')') + 1) + "L" + owner + ";";
                m.instructions.set(mi, new MethodInsnNode(INVOKESTATIC, PERF, factory, factoryDesc, false));
                n++;
            }
        }
        changes += n;
        System.out.println("  new " + owner + ctorDesc + " -> TLPerf." + factory + " x" + n);
    }
}
