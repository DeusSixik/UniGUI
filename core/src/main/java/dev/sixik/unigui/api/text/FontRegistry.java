package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Map;

/**
 * Registry of fonts loaded independently of Minecraft resource/font managers.
 *
 * <p>This contract is required for standalone renderers, editor previews, and cases where UniGUI
 * operates with its own font set. The registry stores {@link FontFace} instances by string id and
 * provides a default face for widgets that do not specify an explicit font.</p>
 *
 * @see Fonts#global()
 */
@AiDoc(
        summary = "Registry interface for registering, loading, and looking up FontFace instances by unique identifiers.",
        purpose = "Manages the lifecycle and discovery of fonts across UI screens and widgets.",
        useWhen = {"Registering custom TTF/Type1 fonts or querying registered fonts."},
        related = {"FontFace", "DefaultFontRegistry", "Fonts"}
)
public interface FontRegistry {
    /**
     * Loads a font face from a file.
     *
     * @param id   stable font id within the registry
     * @param path path to the font file
     * @return the registered face
     * @throws IOException if the file cannot be read or parsed
     */
    FontFace register(String id, Path path) throws IOException;

    /**
     * Loads a font face from a stream.
     *
     * @param id    stable font id within the registry
     * @param input stream containing font data; stream closing ownership depends on the implementation
     * @return the registered face
     * @throws IOException if the stream cannot be read or parsed
     */
    FontFace register(String id, InputStream input) throws IOException;

    /**
     * Loads a font face from a byte array.
     *
     * @param id   stable font id within the registry
     * @param data font data
     * @return the registered face
     * @throws IOException if the data cannot be parsed
     */
    FontFace register(String id, byte[] data) throws IOException;

    /**
     * Looks up a registered font face.
     *
     * @param id font id
     * @return the face, or {@code null} if the id is unknown
     */
    FontFace find(String id);

    /**
     * Returns the default face for text widgets.
     *
     * @return the default font face
     */
    FontFace defaultFace();

    /**
     * Sets the default face for widgets without an explicit font.
     *
     * @param face the new default face
     */
    void defaultFace(FontFace face);

    /**
     * Returns a snapshot or read-only view of registered fonts.
     *
     * @return map of {@code fontId -> fontFace}
     */
    Map<String, FontFace> faces();
}