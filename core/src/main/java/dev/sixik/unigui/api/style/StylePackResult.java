package dev.sixik.unigui.api.style;

import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.List;
import java.util.Optional;

/**
 * Result of tolerant {@link StylePack} XML loading for editor and hot-reload scenarios.
 *
 * <p>Unlike strict {@link StylePackXml#parse(String)}, the editor path must return a partially
 * loaded pack even when errors occur so the user can see as much valid data as possible alongside
 * the diagnostics list. {@link #throwIfDiagnostics()} converts the result back to strict behavior.</p>
 *
 * @param pack        loaded or partially loaded style pack
 * @param diagnostics diagnostics collected during loading
 */
public record StylePackResult(StylePack pack, List<UiDiagnostic> diagnostics) {
    /**
     * Normalizes missing pack and diagnostics values.
     */
    public StylePackResult {
        pack = pack == null ? StylePack.create("style-pack") : pack;
        diagnostics = List.copyOf(diagnostics == null ? List.of() : diagnostics);
    }

    /**
     * @return {@code true} if loading produced at least one diagnostic
     */
    public boolean hasDiagnostics() {
        return !diagnostics.isEmpty();
    }

    /**
     * @return {@code true} if no diagnostics were produced
     */
    public boolean valid() {
        return diagnostics.isEmpty();
    }

    /**
     * @return the first diagnostic or {@link Optional#empty()}
     */
    public Optional<UiDiagnostic> firstDiagnostic() {
        return diagnostics.isEmpty() ? Optional.empty() : Optional.of(diagnostics.get(0));
    }

    /**
     * @return diagnostic message strings only
     */
    public List<String> diagnosticMessages() {
        return diagnostics.stream().map(UiDiagnostic::message).toList();
    }

    /**
     * Throws {@link XamlLoadException} if this result contains any diagnostics.
     *
     * @return this result if no diagnostics are present
     */
    public StylePackResult throwIfDiagnostics() {
        if (hasDiagnostics()) {
            throw new XamlLoadException(diagnostics);
        }
        return this;
    }
}