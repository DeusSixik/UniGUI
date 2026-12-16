package dev.sixik.unigui.widgets.interaction;

import java.util.List;

/**
 * Даёт построчному токенизатору интерфейс {@link CodeTokenizer} для разбора документа целиком.
 */
record LineTokenizerAdapter(CodeLineTokenizer lineTokenizer) implements CodeTokenizer, CodeLineTokenizer {
    @Override
    public List<CodeToken> tokenize(CodeTokenizationContext context) {
        return CodeLineTokenizer.tokenizeDocument(lineTokenizer, context == null ? "" : context.text());
    }

    @Override
    public int tokenizeLine(String line, int startState, TokenSink sink) {
        return lineTokenizer.tokenizeLine(line, startState, sink);
    }
}
