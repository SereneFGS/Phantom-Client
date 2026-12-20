package dev.phantom.client.render;

import java.util.Optional;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import dev.phantom.client.PhantomClient;

/**
 * Eigene Render-Pipelines: Linien ohne Nebel (mit und ohne Tiefentest) und gefüllte Boxen.
 */
public final class PhantomRenderTypes {
	private PhantomRenderTypes() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(PhantomClient.MOD_ID, path);
	}

	private static final RenderPipeline.Snippet LINES_SNIPPET = RenderPipeline
		.builder(RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
		.withVertexShader(id("core/phantom_lines"))
		.withFragmentShader(id("core/phantom_lines"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withCull(false)
		.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH, VertexFormat.Mode.LINES)
		.buildSnippet();

	public static final RenderPipeline LINES_DEPTH_PIPELINE = RenderPipelines.register(
		RenderPipeline.builder(LINES_SNIPPET)
			.withLocation(id("pipeline/lines_depth"))
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build());

	public static final RenderPipeline LINES_SEE_THROUGH_PIPELINE = RenderPipelines.register(
		RenderPipeline.builder(LINES_SNIPPET)
			.withLocation(id("pipeline/lines_see_through"))
			.build());

	public static final RenderPipeline QUADS_DEPTH_PIPELINE = RenderPipelines.register(
		RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(id("pipeline/quads_depth"))
			// Keine Tiefe schreiben, dann müssen die Flächen nicht in jedem Bild sortiert werden
			.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
			.withCull(false)
			.build());

	public static final RenderPipeline QUADS_SEE_THROUGH_PIPELINE = RenderPipelines.register(
		RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(id("pipeline/quads_see_through"))
			.withDepthStencilState(Optional.empty())
			.withCull(false)
			.build());

	private static RenderPipeline chamsPipeline(String name, CompareOp depthTest) {
		return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(id("pipeline/" + name))
			.withShaderDefine("PER_FACE_LIGHTING")
			.withShaderDefine("NO_OVERLAY")
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withDepthStencilState(new DepthStencilState(depthTest, false))
			.withCull(true)
			.build());
	}

	/** Chams: nur dort zeichnen, wo schon etwas davor liegt, oder nur dort, wo nichts davor liegt. */
	public static final RenderPipeline CHAMS_HIDDEN_PIPELINE = chamsPipeline("chams_hidden", CompareOp.GREATER_THAN);
	public static final RenderPipeline CHAMS_VISIBLE_PIPELINE = chamsPipeline("chams_visible",
		CompareOp.LESS_THAN_OR_EQUAL);

	/** RenderTypes erst beim ersten Zeichnen erzeugen. */
	private static final class Types {
		static final RenderType CHAMS_HIDDEN = chams("chams_hidden", CHAMS_HIDDEN_PIPELINE);
		static final RenderType CHAMS_VISIBLE = chams("chams_visible", CHAMS_VISIBLE_PIPELINE);

		private static RenderType chams(String name, RenderPipeline pipeline) {
			return RenderType.create("phantomclient:" + name, RenderSetup.builder(pipeline)
				.withTexture("Sampler0", id("textures/white.png"))
				.useLightmap()
				.createRenderSetup());
		}

		static final RenderType LINES_DEPTH = RenderType.create("phantomclient:lines_depth",
			RenderSetup.builder(LINES_DEPTH_PIPELINE)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
				.createRenderSetup());

		static final RenderType LINES_SEE_THROUGH = RenderType.create("phantomclient:lines_see_through",
			RenderSetup.builder(LINES_SEE_THROUGH_PIPELINE)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
				.createRenderSetup());

		static final RenderType QUADS_DEPTH = RenderType.create("phantomclient:quads_depth",
			RenderSetup.builder(QUADS_DEPTH_PIPELINE)
				.createRenderSetup());

		static final RenderType QUADS_SEE_THROUGH = RenderType.create("phantomclient:quads_see_through",
			RenderSetup.builder(QUADS_SEE_THROUGH_PIPELINE)
				.createRenderSetup());
	}

	public static RenderType lines(boolean seeThrough) {
		return seeThrough ? Types.LINES_SEE_THROUGH : Types.LINES_DEPTH;
	}

	public static RenderType chams(boolean hidden) {
		return hidden ? Types.CHAMS_HIDDEN : Types.CHAMS_VISIBLE;
	}

	public static RenderType quads(boolean seeThrough) {
		return seeThrough ? Types.QUADS_SEE_THROUGH : Types.QUADS_DEPTH;
	}

	/** Lädt die Klasse früh, damit die Pipelines vor dem ersten Ressourcen-Reload registriert sind. */
	public static void init() {
	}
}
