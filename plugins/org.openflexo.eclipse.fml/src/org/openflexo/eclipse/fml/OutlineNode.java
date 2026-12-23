package org.openflexo.eclipse.fml;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.BadPositionCategoryException;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.Position;
import org.eclipse.lsp4j.Range;

/**
 * An object of a unit, as the request fml/outline of the server gives it: the fields that are not transient are the protocol
 * (FMLOutlineNode of fml-lsp). Two nodes of two successive outlines are equal when they are at the same place among the same names and natures, so
 * that the tree keeps what the user collapsed.
 */
public final class OutlineNode {

	private static final Set<String> BEHAVIOURS = Set.of("CreationScheme", "ActionScheme", "DeletionScheme", "SynchronizationScheme",
			"CloningScheme", "NavigationScheme", "EventListener", "FlexoBehaviour");
	private static final Set<String> PROPERTIES = Set.of("ModelSlot", "PrimitiveRole.String", "PrimitiveRole.Date", "PrimitiveRole.Integer",
			"PrimitiveRole.Long", "PrimitiveRole.Float", "PrimitiveRole.Double", "PrimitiveRole.Boolean", "PrimitiveRole.Unknown",
			"FlexoConceptInstanceRole", "FMLVariable", "FlexoRole", "ExpressionProperty", "GetProperty", "AbstractProperty", "FlexoProperty");
	private static final Set<String> OTHERS = Set.of("VirtualModel", "FlexoConcept", "FlexoEnum", "FlexoEnumValue", "FlexoEvent");
	private static final Pattern BEHAVIOUR_NAME = Pattern.compile(".*(Scheme|Behaviour|Listener)");

	String name;
	String nature;
	boolean abstractDeclaration;
	boolean overridesDeclaration;
	/** The type of a property, the signature of a behaviour, or null */
	String detail;
	Range range;
	Range selectionRange;
	List<OutlineNode> children;

	transient OutlineNode parent;
	private transient String id;
	/** The whole object and its name in the document, which keeps them up to date while the text changes */
	transient Position extent;
	transient Position nameExtent;

	/** Links the nodes to their parents and to the text of the document they come from */
	static void attach(List<OutlineNode> nodes, IDocument document, String category)
			throws BadLocationException, BadPositionCategoryException {
		attach(nodes, null, document, category);
	}

	private static void attach(List<OutlineNode> nodes, OutlineNode parent, IDocument document, String category)
			throws BadLocationException, BadPositionCategoryException {
		Map<String, Integer> seen = new HashMap<>();
		for (OutlineNode node : nodes) {
			String key = node.nature + ":" + node.name;
			// Two siblings may share their name and nature: two behaviours with other parameters
			int number = seen.merge(key, 1, Integer::sum);
			node.parent = parent;
			node.id = (parent == null ? "" : parent.id) + "/" + key + "#" + number;
			node.extent = position(node.range, document, category);
			node.nameExtent = node.selectionRange == null ? node.extent : position(node.selectionRange, document, category);
			attach(node.children(), node, document, category);
		}
	}

	private static Position position(Range range, IDocument document, String category)
			throws BadLocationException, BadPositionCategoryException {
		int start = document.getLineOffset(range.getStart().getLine()) + range.getStart().getCharacter();
		int end = document.getLineOffset(range.getEnd().getLine()) + range.getEnd().getCharacter();
		Position position = new Position(start, end - start);
		document.addPosition(category, position);
		return position;
	}

	List<OutlineNode> children() {
		return children == null ? List.of() : children;
	}

	/** The deepest node that holds an offset of the document, or null */
	static OutlineNode at(List<OutlineNode> nodes, int offset) {
		for (OutlineNode node : nodes) {
			if (!node.extent.isDeleted() && node.extent.getOffset() <= offset && offset <= node.extent.getOffset() + node.extent.getLength()) {
				OutlineNode child = at(node.children(), offset);
				return child == null ? node : child;
			}
		}
		return null;
	}

	/**
	 * The icon in icons/fml, built by scripts/MakeFMLIcons.java of openflexo-vscode with the rules of FMLIconLibrary. A nature this version does
	 * not know (a newer server) gets the icon of a behaviour or of a property, after its name.
	 */
	String icon() {
		String known = nature == null ? "FlexoProperty" : nature;
		if (known.startsWith("PrimitiveRole.") && !PROPERTIES.contains(known)) {
			known = "PrimitiveRole.Unknown";
		} else if (!BEHAVIOURS.contains(known) && !PROPERTIES.contains(known) && !OTHERS.contains(known)) {
			known = BEHAVIOUR_NAME.matcher(known).matches() ? "FlexoBehaviour" : "FlexoProperty";
		}
		String suffix = "";
		if (abstractDeclaration && (BEHAVIOURS.contains(known) || known.equals("FlexoConcept"))) {
			suffix = "-abstract";
		} else if (overridesDeclaration && (BEHAVIOURS.contains(known) || PROPERTIES.contains(known))) {
			suffix = "-overrides";
		}
		return "icons/fml/" + known + suffix + ".png";
	}

	/** What follows the name: the signature of a behaviour as it is, the type of a property after a colon */
	String description() {
		return detail == null || detail.isEmpty() ? "" : detail.startsWith("(") ? detail : " : " + detail;
	}

	String toolTip() {
		return nature + (abstractDeclaration ? " (abstract)" : "") + (overridesDeclaration ? " (overrides)" : "") + ": " + name
				+ description();
	}

	@Override
	public boolean equals(Object other) {
		return this == other || other instanceof OutlineNode node && id != null && id.equals(node.id);
	}

	@Override
	public int hashCode() {
		return id == null ? 0 : id.hashCode();
	}

	@Override
	public String toString() {
		return name + description();
	}
}
