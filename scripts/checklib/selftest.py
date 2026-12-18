"""The scripts' own test (check.py --self-test).

It writes a small clean source tree into a temporary directory, outside universal/, checks
that every check passes on it and on an empty tree, and then, for each check, adds one
deliberate violation and checks that it is caught. The documents read are the real ones in
universal/docs. The temporary trees are deleted afterwards.
"""
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

R = 'com/github/crittscott/somestacks'
P = 'com.github.crittscott.somestacks'


def j(path, package, body, imports=()):
    lines = [f'package {package};', ''] + [f'import {i};' for i in imports] + ['', body.strip(), '']
    return path, '\n'.join(lines)


def core(pkg, cls, body, imports=(), client=False):
    root = 'core/client/java' if client else 'core/java'
    sub = ('client/' if client else '') + pkg
    return j(f'{root}/{R}/{sub}/{cls}.java', f'{P}.{sub.replace("/", ".")}', body, imports)


CLEAN = dict([
    core('contents', 'Contents', '''
/** What one stack block holds. */
public final class Contents {
    private final ItemStack[] stacks;
    public Contents(ItemStack[] stacks) { this.stacks = stacks.clone(); }
    public ItemStack copyOf(int slot) { return stacks[slot].copy(); }
    public int size() { return stacks.length; }
}''', ['net.minecraft.world.item.ItemStack']),
    core('scope', 'Scope', '''
public final class Scope {
    private static Scope server;
    private static Scope clientSession;
    private static Scope game;
    private static final AtomicInteger NEXT_KEY = new AtomicInteger();
    public static final class Key<T> {}
}''', ['java.util.concurrent.atomic.AtomicInteger']),
    core('platform', 'Platform', 'public interface Platform {}'),
    core('platform', 'Texts', '''
public final class Texts {
    private static Map<String, String> texts;
}''', ['java.util.Map']),
    core('platform', 'SafeFile', '''
public final class SafeFile {
    private static Platform platform;
    public static void write(Path path, String text) throws IOException { Files.writeString(path, text); }
}''', ['java.io.IOException', 'java.nio.file.Files', 'java.nio.file.Path']),
    core('stacktype', 'StackType', '''
public final class StackType {
    public static final StackType STORAGE = new StackType();
    public boolean admits(ItemStack stack) { return true; }
}''', ['net.minecraft.world.item.ItemStack']),
    core('stacktype', 'StorageType', 'final class StorageType {}'),
    core('policy', 'Policy', '''
public final class Policy {
    Config values;
}''', ['com.electronwill.nightconfig.core.Config']),
    core('protection', 'ClaimMod', '''
public interface ClaimMod {
    String name();
    boolean mayBuild(Object actor, BlockPos pos);
}''', ['net.minecraft.core.BlockPos']),
    core('protection', 'Protection', '''
public final class Protection {
    boolean mayBuild(ClaimMod claim, Level level, Player player, BlockPos pos) {
        return level.mayInteract(player, pos) && claim.mayBuild(player, pos);
    }
}''', ['net.minecraft.core.BlockPos', 'net.minecraft.world.entity.player.Player', 'net.minecraft.world.level.Level']),
    core('saving', 'Saving', '''
public final class Saving {
    void write(CompoundTag tag) { tag.putInt("Form", 3); }
}''', ['net.minecraft.nbt.CompoundTag']),
    core('pile', 'Pile', '''
public final class Pile {
    private final Protection protection = null;
    void publish(Level level, BlockPos pos, BlockState state) { level.setBlock(pos, state, 3); }
    boolean deposit(StackType type, ItemStack stack) { return type.admits(stack); }
}''', ['net.minecraft.core.BlockPos', 'net.minecraft.world.item.ItemStack', 'net.minecraft.world.level.Level',
       'net.minecraft.world.level.block.state.BlockState', f'{P}.stacktype.StackType', f'{P}.protection.Protection']),
    core('pile', 'StackBlockEntity', 'public class StackBlockEntity {}'),
    core('gesture', 'Gesture', '''
public final class Gesture {
    private final GestureTable table = new GestureTable();
}'''),
    core('gesture', 'GestureTable', 'final class GestureTable {}'),
    core('gesture', 'StackMode', 'public enum StackMode { ONE, ALL }'),
    core('gesture', 'ClickState', 'public final class ClickState {}'),
    core('network', 'ClientSide', 'public interface ClientSide { void receive(Object policy); }'),
    core('network', 'Network', '''
public final class Network {
    private static ClientSide clientSide;
    static void send(Object policy) { clientSide.receive(policy); }
}'''),
    core('block', 'StackBlock', '''
public class StackBlock extends StackPathfinding {
    public StackBlock(Properties properties) { super(properties); }
    @Override
    public boolean canBeReplaced(BlockState state, Fluid fluid) { return false; }
}''', [f'{P}.shim.pathfinding.StackPathfinding', 'net.minecraft.world.level.block.state.BlockState',
       'net.minecraft.world.level.material.Fluid']),
    core('appearance', 'Appearance', '''
public final class Appearance {
    private static int resourceGeneration;
    private static int profileGeneration;
    void draw(ItemRender render) {}
}''', [f'{P}.shim.client.itemrender.ItemRender'], client=True),
    core('network', 'ClientNetwork', '''
public final class ClientNetwork implements ClientSide {
    @Override
    public void receive(Object policy) {}
}''', [f'{P}.network.ClientSide'], client=True),
    j(f'shim/pathfinding/1.20.1/java/{R}/shim/pathfinding/StackPathfinding.java', f'{P}.shim.pathfinding', '''
public abstract class StackPathfinding extends Block {
    protected StackPathfinding(Properties properties) { super(properties); }
    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) { return false; }
}''', ['net.minecraft.world.level.block.Block']),
    j(f'shim/pathfinding/1.21.1/java/{R}/shim/pathfinding/StackPathfinding.java', f'{P}.shim.pathfinding', '''
public abstract class StackPathfinding extends Block {
    protected StackPathfinding(Properties properties) { super(properties); }
    @Override
    public boolean isPathfindable(BlockState state, PathComputationType type) { return false; }
}''', ['net.minecraft.world.level.block.Block']),
    j(f'shim/blockconstruction/shared/java/{R}/shim/blockconstruction/StackConstruction.java',
      f'{P}.shim.blockconstruction', 'public abstract class StackConstruction {}'),
    j(f'shim/blocklight/1.20.1/java/{R}/shim/blocklight/StackLight.java', f'{P}.shim.blocklight',
      'public abstract class StackLight extends StackConstruction {}', [f'{P}.shim.blockconstruction.StackConstruction']),
    j(f'shim/itemrender/1.20.1/client/java/{R}/shim/client/itemrender/ItemRender.java', f'{P}.shim.client.itemrender', '''
public final class ItemRender {
    Object resolve(ItemRenderer renderer, ItemStack stack) { return renderer.getModel(stack, null, null, 0); }
}''', ['net.minecraft.client.renderer.entity.ItemRenderer', 'net.minecraft.world.item.ItemStack']),
    j(f'shim/itemdata/1.20.1/java/{R}/shim/itemdata/ItemData.java', f'{P}.shim.itemdata', '''
public final class ItemData {
    Object fixer() { return DataFixers.getDataFixer(); }
}''', ['net.minecraft.util.datafix.DataFixers']),
    j(f'loader/fabric/java/{R}/fabric/platform/FabricPlatform.java', f'{P}.fabric.platform', '''
public final class FabricPlatform implements Platform, ModInitializer {
    @Override
    public void onInitialize() {}
}''', [f'{P}.platform.Platform', 'net.fabricmc.api.ModInitializer']),
    j(f'loader/fabric/java/{R}/fabric/protection/FabricEvents.java', f'{P}.fabric.protection', '''
public final class FabricEvents {
    void click() { UseBlockCallback.EVENT.invoker().interact(null, null, null, null); }
    void broken() { PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(null, null, null, null, null); }
}''', ['net.fabricmc.fabric.api.event.player.UseBlockCallback',
       'net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents']),
    j(f'loader/fabric/shim/protection/1.20.1/java/{R}/fabric/shim/protection/opac/OpacClaims.java',
      f'{P}.fabric.shim.protection.opac', '''
public final class OpacClaims implements ClaimMod {
    @Override
    public String name() { return "opac"; }
    @Override
    public boolean mayBuild(Object actor, BlockPos pos) { return OpenPACServerAPI.class != null; }
}''', [f'{P}.protection.ClaimMod', 'net.minecraft.core.BlockPos', 'xaero.pac.common.server.api.OpenPACServerAPI']),
    j(f'loader/fabric/client/java/{R}/fabric/client/gesture/FabricClick.java', f'{P}.fabric.client.gesture', '''
public final class FabricClick {
    Minecraft game;
}''', ['net.minecraft.client.Minecraft']),
])

PROTOCOL = '''version 10
file core/java/*/network/*.java
fingerprint none
'''

PILE_IMPORTS = ['net.minecraft.core.BlockPos', 'net.minecraft.world.level.Level',
                'net.minecraft.world.level.block.state.BlockState']


def pile_with(body, imports=()):
    return dict([core('pile', 'Extra', 'final class Extra {\n' + body + '\n}', list(PILE_IMPORTS) + list(imports))])


def fabric_with(name, body, imports=(), concept='protection'):
    return dict([j(f'loader/fabric/java/{R}/fabric/{concept}/{name}.java', f'{P}.fabric.{concept}',
                   f'final class {name} {{\n{body}\n}}', imports)])


LONG = '\n'.join(f'    int field{i} = {i};' for i in range(205))

# (check, expected text in a failure line, files to add or replace)
VIOLATIONS = [
    ('deps', 'DS-6', dict([core('contents', 'Reach', 'final class Reach { Pile pile; }', [f'{P}.pile.Pile'])])),
    ('deps', 'dependency cycle', dict([core('stacktype', 'Back', 'final class Back { Pile pile; }', [f'{P}.pile.Pile'])])),
    ('deps', 'DS-9', pile_with('    Minecraft game;', ['net.minecraft.client.Minecraft'])),
    ('deps', 'Gson', dict([core('gesture', 'Json', 'final class Json { Gson gson; }', ['com.google.gson.Gson'])])),
    ('deps', 'ADR-1 §11', pile_with('    ModInitializer entry;', ['net.fabricmc.api.ModInitializer'])),
    ('deps', 'ADR-1 §6', dict([j(f'shim/blocklight/1.20.1/java/{R}/shim/blocklight/Reach.java', f'{P}.shim.blocklight',
                                'final class Reach { Pile pile; }', [f'{P}.pile.Pile'])])),
    ('deps', 'ClientSide', dict([core('network', 'ProtocolCheck', 'final class ProtocolCheck { ClientSide side; }')])),
    ('deps', 'only Protection calls mayInteract', pile_with(
        '    boolean ask(Level level) { return level.mayInteract(null, null); }')),
    ('deps', 'GestureTable is reached only through Gesture', dict([core(
        'gesture', 'ClickOutcome', 'public enum ClickOutcome { NOTHING; GestureTable table; }')])),
    ('tree', 'ADR-2 §12', dict([j(f'shim/blocklight/1.20.1/java/{R}/pile/Sneak.java', f'{P}.pile', 'final class Sneak {}')])),
    ('tree', 'version/ holds no Java', {'version/1.20.1/Stray.java': 'class Stray {}\n'}),
    ('tree', 'DS-8', dict([j(f'loader/fabric/java/{R}/fabric/FabricHelper.java', f'{P}.fabric', 'final class FabricHelper {}')])),
    ('tree', 'not in architecture.md §2.2', dict([core('util', 'Helper', 'final class Helper {}')])),
    ('tree', 'is not in variant', dict([j(f'shim/pathfinding/1.21.1/java/{R}/shim/pathfinding/Extra.java',
                                             f'{P}.shim.pathfinding', 'public final class Extra {}')])),
    ('public', 'DS-2', dict([core('stacktype', 'StorageType', 'public final class StorageType {}')])),
    ('abbrev', 'VO-5', pile_with('    private int slotIdx;')),
    ('stacktype', 'AR-5', pile_with('    boolean storage(StackType type) { return type == StackType.STORAGE; }',
                                    [f'{P}.stacktype.StackType'])),
    ('static', 'AR-13', pile_with('    private static int counter;')),
    ('static', 'holds a Scope', pile_with('    private static Scope kept;', [f'{P}.scope.Scope'])),
    ('static', 'server object', dict([core('appearance', 'Lookup', '''final class Lookup {
    void find(ServerLevel level) { Scope.of(level); }
}''', [f'{P}.scope.Scope', 'net.minecraft.server.level.ServerLevel'], client=True)])),
    ('calls', 'setBlock is called outside pile', dict([core('gesture', 'Turn', '''final class Turn {
    void turn(Level level, BlockPos pos, BlockState state) { level.setBlock(pos, state, 3); }
}''', PILE_IMPORTS)])),
    ('calls', 'setChanged', pile_with('    void mark(StackBlockEntity entity) { entity.setChanged(); }')),
    ('calls', 'overridden in more than one class', dict([core('block', 'Other', '''public class Other extends Block {
    @Override
    public boolean canBeReplaced(BlockState state, Fluid fluid) { return false; }
}''', ['net.minecraft.world.level.material.Fluid'])])),
    ('adr2', 'returns an array', dict([core('contents', 'Contents', '''
public final class Contents {
    private final ItemStack[] stacks = null;
    public ItemStack[] stacks() { return stacks; }
}''', ['net.minecraft.world.item.ItemStack'])])),
    ('adr2', 'is not final', dict([core('contents', 'Contents', '''
public final class Contents {
    private int size;
}''')])),
    ('adr3', 'sent from 2 classes', fabric_with('MoreEvents', '    void place() { UseBlockCallback.EVENT.invoker(); }',
                                                 ['net.fabricmc.fabric.api.event.player.UseBlockCallback'])),
    ('adr3', 'claim mod OPAC', pile_with('    OpenPACServerAPI api;', ['xaero.pac.common.server.api.OpenPACServerAPI'])),
    ('adr4', 'a torch', fabric_with('Torches', '    Object torch = Items.TORCH;', ['net.minecraft.world.item.Items'],
                                    concept='gesture')),
    ('adr5', 'the message ClickState', fabric_with('Queue', '    ClickState state;', [f'{P}.gesture.ClickState'],
                                                   concept='network')),
    ('adr6', 'saved key "Form"', pile_with('    String key = "Form";')),
    ('adr6', 'data fixer', dict([core('saving', 'Fix', '''final class Fix {
    Object fixer() { return DataFixers.getDataFixer(); }
}''', ['net.minecraft.util.datafix.DataFixers'])])),
    ('adr7', 'resolves a model', dict([core('appearance', 'Draw', '''final class Draw {
    Object model(ItemRenderer renderer) { return renderer.getModel(null, null, null, 0); }
}''', ['net.minecraft.client.renderer.entity.ItemRenderer'], client=True)])),
    ('adr8', 'outside SafeFile', pile_with('    void save(java.nio.file.Path p) throws Exception { '
                                           'java.nio.file.Files.writeString(p, ""); }')),
    ('adr8', 'config system', pile_with('    Object spec = ForgeConfigSpec.class;')),
    ('adr9', 'admission is asked only by deposit', dict([core('gesture', 'Ask', '''final class Ask {
    boolean ask(StackType type) { return type.admits(null); }
}''', [f'{P}.stacktype.StackType'])])),
    ('adr9', 'path-type hook', dict([core('block', 'Path', '''final class Path {
    Object getBlockPathType() { return null; }
}''')])),
    ('protocol', 'the files that define the protocol changed', dict([core('network', 'Network', '''
public final class Network {
    private static ClientSide clientSide;
    static void send(Object policy) { clientSide.receive(policy); clientSide.receive(null); }
}''')])),
]


def write_tree(root, files):
    for rel, text in files.items():
        p = Path(root) / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(text, encoding='utf-8')


def run_check(check_py, root, *args):
    docs = Path(check_py).resolve().parent.parent / 'docs'
    cmd = [sys.executable, str(check_py), '--root', str(root), '--docs', str(docs),
           '--protocol', str(Path(root) / 'protocol.txt'), *args]
    p = subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8')
    return p.returncode, p.stdout + p.stderr


def run(check_py):
    base = Path(tempfile.mkdtemp(prefix='somestacks-checks-'))
    failures = 0
    try:
        empty = base / 'empty'
        empty.mkdir()
        (empty / 'protocol.txt').write_text(PROTOCOL, encoding='utf-8')
        code, out = run_check(check_py, empty)
        ok = code == 0
        failures += not ok
        print(f'{"pass" if ok else "FAIL"}  empty tree: exit {code}')
        if not ok:
            print(out)

        clean = base / 'clean'
        write_tree(clean, CLEAN)
        (clean / 'protocol.txt').write_text(PROTOCOL, encoding='utf-8')
        run_check(check_py, clean, '--update-protocol')
        code, out = run_check(check_py, clean)
        ok = code == 0
        failures += not ok
        print(f'{"pass" if ok else "FAIL"}  clean tree: exit {code}')
        if not ok:
            print(out)

        code, out = run_check(check_py, clean, 'size')
        big = base / 'size'
        shutil.copytree(clean, big)
        write_tree(big, pile_with(LONG))
        code, out = run_check(check_py, big, 'size')
        ok = code == 0 and 'over 200' in out
        failures += not ok
        print(f'{"pass" if ok else "FAIL"}  size: a 207-line class is reported and does not fail (exit {code})')

        for i, (check, expect, files) in enumerate(VIOLATIONS):
            t = base / f'v{i}'
            shutil.copytree(clean, t)
            write_tree(t, files)
            code, out = run_check(check_py, t, check)
            lines = [ln for ln in out.splitlines() if expect in ln and not ln.startswith('  note')]
            ok = code == 1 and bool(lines)
            failures += not ok
            print(f'{"pass" if ok else "FAIL"}  {check}: {expect}' + (f'  -> {lines[0]}' if lines else ''))
            if not ok:
                print(out)

        t = base / 'protocol'
        shutil.copytree(clean, t)
        write_tree(t, VIOLATIONS[-1][2])
        c1, o1 = run_check(check_py, t, '--update-protocol')
        with open(t / 'protocol.txt', 'a', encoding='utf-8') as fh:
            fh.write('reason a second call to the same method; nothing both sides share changed\n')
        c2, o2 = run_check(check_py, t, '--update-protocol')
        c3, o3 = run_check(check_py, t, 'protocol')
        ok = c1 == 1 and c2 == 0 and c3 == 0
        failures += not ok
        print(f'{"pass" if ok else "FAIL"}  protocol: update refused without a reason, accepted with one, then passes')
        if not ok:
            print(o1, o2, o3)
    finally:
        shutil.rmtree(base, ignore_errors=True)
    print(f'\n{"self-test passed" if not failures else f"self-test: {failures} failed"}')
    return 1 if failures else 0
