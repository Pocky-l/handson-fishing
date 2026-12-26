package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.NodePainter;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.client.book.Book;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.handson_fishing.HandsOnFishing;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;

/**
 * The journal opened from the hand (flat play): the held book itself leaves the hand, comes undone before the eyes and opens, and goes
 * back the same way. The library's book does the reading (pages, links, turning, sizing) and draws only its pages; the book under them is
 * {@link JournalBody}. The library also grows its book from nothing on the way in and hangs it smaller while it is shut; here the size
 * from the hand to the page is one, so those two are kept from the node ({@link Seen}).
 */
public final class JournalBehavior implements StationBehavior {
    /** The covers turn slower than the library's own on opening, to be seen; shutting on the way back to the hand they keep its pace. */
    private static final float OPENING_PACE = 0.6F;
    /** The cord comes undone once the book has come this much of its way. */
    private static final float UNTIES_FROM = 0.35F;
    /** Seconds to go over to the size the player gave the open book. */
    private static final float SIZING = 0.2F;
    /** The pages' height over the fold where the pointer is asked for, and the ribbon's tail under them, book pixels. */
    private static final float PAGES_AT = 0.78F;
    private static final float TAIL_LEFT = -2.26F;
    private static final float TAIL_RIGHT = -1.1F;
    private static final float TAIL_TOP = -2.98F;
    private static final float TAIL_LOW = -5.0F;
    /** Where the library's own ribbon hung, on the head of the right page: clear in our paper, and no longer a way out. */
    private static final float OLD_LEFT = -4.2F;
    private static final float OLD_RIGHT = -3.57F;
    private static final float OLD_LOW = 1.9F;
    private static final float PULLED = 0.5F;
    private static final Component CLOSE = Component.translatable("journal." + HandsOnFishing.MOD_ID + ".close");

    /** The size the open book was left at, for the way out of the hand next time. */
    private static float size = 1.0F;

    private final AnglerJournal source = new AnglerJournal();
    private final Book book = new Book(source, AnglerJournal.STYLE);
    private final StationBehavior inner = book.behavior();
    private final Cord cord = new Cord();
    private final Calm calm = new Calm();
    private Seen seen;
    /** The size the library drew its book at last; ours when it came open, and how far it has gone over to the library's. */
    private float given = 1.0F;
    private float sizeFrom = 1.0F;
    private float sized;
    private boolean overTail;
    private float pulled;

    @Override
    public void onSceneReady(StationView view) {
        inner.onSceneReady(view);
        seen = null;
        view.node(AnglerJournal.STYLE.node()).ifPresent(node -> node.setPainter(new NodePainter() {
            @Override
            public boolean smooth() {
                return true;
            }

            @Override
            public void paint(PoseStack pose, MultiBufferSource buffers, int light) {
                // Lit as the hand's own at first, and as light as the pages by the time they are read.
                int least = Math.round(AnglerJournal.STYLE.leastLight() * DiegesisClient.arrival());
                JournalBody.paint(pose, buffers, JournalBody.atLeast(light, least), book.openness(), cord, pulled);
                book.paint(pose, PlainPages.of(buffers), light);
            }
        }));
    }

    @Override
    public void onOpen(StationView view) {
        inner.onOpen(view);
    }

    @Override
    public void onClose(StationView view) {
        inner.onClose(view);
    }

    @Override
    public void frame(StationView view, float deltaSeconds) {
        if (seen == null || seen.view != view) {
            seen = new Seen(view);
        }
        float arrival = DiegesisClient.arrival();
        boolean turning = book.openness() > 0.0F && book.openness() < 1.0F;
        float step = turning && (book.isOpen() || arrival >= 1.0F) ? deltaSeconds * OPENING_PACE : deltaSeconds;
        calm.step(step);
        inner.frame(seen.proxy, step);
        NodeView node = view.node(AnglerJournal.STYLE.node()).orElse(null);
        if (node == null || !isMine(view)) {
            return;
        }
        float openness = book.openness();
        if (openness >= 1.0F && arrival >= 1.0F) {
            // The player can size the open book: the library's size counts there, gone over to where it is not ours yet.
            if (sized <= 0.0F) {
                sizeFrom = size;
            }
            sized = Math.min(1.0F, sized + deltaSeconds / SIZING);
            size = Mth.lerp(sized, sizeFrom, given);
        } else {
            sized = 0.0F;
        }
        node.scaleTo(size, 0.0F);
        cord.step(deltaSeconds, openness > 0.0F || book.isOpen() && arrival > UNTIES_FROM, openness);

        boolean tail = openness >= 1.0F && isOnTail(view);
        if (tail != overTail) {
            overTail = tail;
            node.setTooltip(tail ? CLOSE : null);
        }
        pulled = Mth.lerp(Math.min(1.0F, deltaSeconds * 14.0F), pulled, tail ? PULLED : 0.0F);
    }

    @Override
    public void onEvent(StationView view, SceneEvent event) {
        if (event instanceof SceneEvent.Click click && AnglerJournal.STYLE.node().equals(click.node()) && takesClick(view)) {
            return;
        }
        inner.onEvent(view, event);
    }

    @Override
    public boolean onItemClick(StationView view, String node, ItemStack stack, int button, boolean shift) {
        return AnglerJournal.STYLE.node().equals(node) && takesClick(view) || inner.onItemClick(view, node, stack, button, shift);
    }

    @Override
    public boolean onScroll(StationView view, String node, double amount) {
        return inner.onScroll(view, node, amount);
    }

    @Override
    public boolean onKey(StationView view, int keyCode, int scanCode, int modifiers) {
        return inner.onKey(view, keyCode, scanCode, modifiers);
    }

    @Override
    public boolean onChar(StationView view, char character, int modifiers) {
        return inner.onChar(view, character, modifiers);
    }

    // ---- The ribbon ----

    /** A click on the ribbon's tail shuts the book; one where the library's ribbon was does nothing. */
    private boolean takesClick(StationView view) {
        if (!book.isOpen() || book.openness() < 1.0F) {
            return false;
        }
        if (isOnTail(view)) {
            book.toggle(view);
            return true;
        }
        Vector3f at = view.pointerOn(AnglerJournal.STYLE.node(), PAGES_AT).orElse(null);
        return at != null && at.x > OLD_LEFT && at.x < OLD_RIGHT && at.z > OLD_LOW;
    }

    private static boolean isOnTail(StationView view) {
        Vector3f at = view.pointerOn(AnglerJournal.STYLE.node(), PAGES_AT).orElse(null);
        return at != null && at.x > TAIL_LEFT && at.x < TAIL_RIGHT && at.z > TAIL_LOW && at.z < TAIL_TOP;
    }

    // ---- What the library's book sees ----

    /** Whether this is the station the local player works at, the ways there and back included. */
    private static boolean isMine(StationView view) {
        return DiegesisClient.focusedStation().map(focused -> focused.pos().equals(view.pos())).orElse(false);
    }

    /**
     * The station as the library's book sees it: the same, but for the size of the book's node, which is only noted while the station is
     * the player's, for its hiding, which is not done then, and for its swaying in the air, which is made {@link Calm}.
     */
    private final class Seen {
        private final StationView view;
        private final StationView proxy;
        private NodeView node;
        private NodeView nodeProxy;

        private Seen(StationView view) {
            this.view = view;
            this.proxy = proxy(StationView.class, (self, method, args) -> {
                Object answer = call(view, method, args);
                boolean ours = method.getName().equals("node") && args != null && args.length == 1
                        && AnglerJournal.STYLE.node().equals(args[0]);
                return ours ? ((Optional<?>) answer).map(found -> node((NodeView) found)) : answer;
            });
        }

        private NodeView node(NodeView found) {
            if (found != node) {
                node = found;
                nodeProxy = proxy(NodeView.class, (self, method, args) -> {
                    if (method.getName().equals("scaleTo") && isMine(view)) {
                        given = (float) args[0];
                        return null;
                    }
                    if (method.getName().equals("setVisible") && isMine(view)) {
                        found.setVisible(source.shown());
                        return null;
                    }
                    if (method.getName().equals("moveTo") && args.length == 4) {
                        found.moveTo((float) args[0], calm.height((float) args[0], (float) args[1], (float) args[2]), (float) args[2],
                                (float) args[3]);
                        return null;
                    }
                    if (method.getName().equals("rotateTo") && args.length == 4) {
                        Vector3f turn = calm.turn((float) args[0], (float) args[1], (float) args[2]);
                        found.rotateTo(turn.x, turn.y, turn.z, (float) args[3]);
                        return null;
                    }
                    return call(found, method, args);
                });
            }
            return nodeProxy;
        }
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private static Object call(Object on, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
