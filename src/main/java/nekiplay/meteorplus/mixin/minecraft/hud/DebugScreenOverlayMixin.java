package nekiplay.meteorplus.mixin.minecraft.hud;

import com.mojang.datafixers.util.Pair;
import meteordevelopment.meteorclient.MeteorClient;
import nekiplay.main.events.hud.DebugDrawTextEvent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(value = DebugGroupContents.class, priority = 1001)
public class DebugScreenOverlayMixin {
	@Shadow @Final private List<String> lines;
	@Shadow @Final private List<Pair<String, Component>> facts;

	@Inject(
		method = "extract",
		at = @At("HEAD")
	)
	private void modifyExtractedLines(GuiGraphicsExtractor graphics, int x, Font font, DebugColumn.Side side, int screenWidth, CallbackInfoReturnable<Rect2i> cir) {
		if (lines.isEmpty() && facts.isEmpty()) return;

		// 26.4 stores debug text in two lists and renders facts before lines.
		// Expose both to the event in render order, then map the result back.
		List<String> factTexts = new ArrayList<>(facts.size());
		Map<String, Deque<Integer>> factsByPrefix = new HashMap<>();
		List<String> displayedLines = new ArrayList<>(facts.size() + lines.size());

		for (int i = 0; i < facts.size(); i++) {
			Pair<String, Component> fact = facts.get(i);
			String prefix = fact.getFirst() + ": ";
			String rendered = prefix + fact.getSecond().getString();

			factTexts.add(rendered);
			displayedLines.add(rendered);

			Deque<Integer> indices = factsByPrefix.get(prefix);
			if (indices == null) {
				indices = new ArrayDeque<>();
				factsByPrefix.put(prefix, indices);
			}
			indices.addLast(i);
		}
		displayedLines.addAll(lines);

		List<String> snapshot = new ArrayList<>(displayedLines);

		DebugDrawTextEvent event = DebugDrawTextEvent.get(displayedLines, side == DebugColumn.Side.LEFT);
		MeteorClient.EVENT_BUS.post(event);

		if (event.isCancelled()) {
			event.setCancelled(false);
			lines.clear();
			facts.clear();
			return;
		}

		if (displayedLines.equals(snapshot)) return;

		List<String> newLines = new ArrayList<>(lines.size());
		List<Pair<String, Component>> newFacts = new ArrayList<>(facts.size());
		for (String line : displayedLines) {
			Pair<String, Component> fact = takeFact(line, facts, factTexts, factsByPrefix);
			if (fact != null) {
				newFacts.add(fact);
			} else {
				newLines.add(line);
			}
		}

		if (!newLines.equals(lines)) {
			lines.clear();
			lines.addAll(newLines);
		}
		if (!newFacts.equals(facts)) {
			facts.clear();
			facts.addAll(newFacts);
		}
	}

	@Unique
	private static Pair<String, Component> takeFact(String line, List<Pair<String, Component>> facts, List<String> factTexts, Map<String, Deque<Integer>> factsByPrefix) {
		String matchedPrefix = null;
		for (String prefix : factsByPrefix.keySet()) {
			if (line.startsWith(prefix) && (matchedPrefix == null || prefix.length() > matchedPrefix.length())) {
				matchedPrefix = prefix;
			}
		}
		if (matchedPrefix == null) return null;

		Deque<Integer> remaining = factsByPrefix.get(matchedPrefix);
		if (remaining.isEmpty()) return null;

		// Untouched facts keep their original component and style.
		Integer exact = null;
		for (Integer candidate : remaining) {
			if (factTexts.get(candidate).equals(line)) {
				exact = candidate;
				break;
			}
		}
		if (exact != null) {
			remaining.remove(exact);
			return facts.get(exact);
		}

		Integer index = remaining.pollFirst();
		if (index == null) return null;

		Pair<String, Component> original = facts.get(index);
		Component value = rebuildValue(original.getSecond(), line.substring(matchedPrefix.length()));
		return Pair.of(original.getFirst(), value);
	}

	@Unique
	private static Component rebuildValue(Component original, String text) {
		List<String> spanTexts = new ArrayList<>();
		List<Style> spanStyles = new ArrayList<>();
		collectSpans(original, Style.EMPTY, spanTexts, spanStyles);

		Style uniformStyle = original.getStyle();
		for (Style style : spanStyles) {
			if (style.getColor() != null) {
				uniformStyle = style;
				break;
			}
		}

		// Rebuild the value using the original styled segments as a template, so
		// colored values and plain separators keep their original look.
		MutableComponent rebuilt = Component.empty().withStyle(original.getStyle());
		int pos = 0;
		int i = 0;
		while (i < spanTexts.size()) {
			Style style = spanStyles.get(i);
			if (style.getColor() == null) {
				String separator = spanTexts.get(i);
				if (!text.startsWith(separator, pos)) return Component.literal(text).withStyle(uniformStyle);
				rebuilt.append(Component.literal(separator).withStyle(style));
				pos += separator.length();
				i++;
				continue;
			}

			Style chunkStyle = style;
			int next = i + 1;
			while (next < spanTexts.size() && spanStyles.get(next).getColor() != null) {
				if (!spanStyles.get(next).equals(chunkStyle)) return Component.literal(text).withStyle(uniformStyle);
				next++;
			}

			if (next < spanTexts.size()) {
				String separator = spanTexts.get(next);
				int index = text.indexOf(separator, pos);
				if (index < 0) return Component.literal(text).withStyle(uniformStyle);
				if (index > pos) {
					rebuilt.append(Component.literal(text.substring(pos, index)).withStyle(chunkStyle));
				}
				rebuilt.append(Component.literal(separator).withStyle(spanStyles.get(next)));
				pos = index + separator.length();
			} else {
				if (pos < text.length()) {
					rebuilt.append(Component.literal(text.substring(pos)).withStyle(chunkStyle));
				}
				pos = text.length();
			}
			i = next + 1;
		}

		if (pos != text.length()) {
			return Component.literal(text).withStyle(uniformStyle);
		}
		return rebuilt;
	}

	@Unique
	private static void collectSpans(Component component, Style parentStyle, List<String> texts, List<Style> styles) {
		Style style = component.getStyle().applyTo(parentStyle);
		if (component.getContents() instanceof PlainTextContents plain) {
			String text = plain.text();
			if (!text.isEmpty()) {
				texts.add(text);
				styles.add(style);
			}
		}
		for (Component sibling : component.getSiblings()) {
			collectSpans(sibling, style, texts, styles);
		}
	}
}
