package eu.snaketech.faktur4j.web.stax;

/** Hands out the events that {@link XMLInputFactory} got from the browser. */
final class DomEventReader implements XMLStreamReader {

    private final String[] fields;
    private int position;
    private int type;
    private String prefix;
    private String localName;
    private String namespace;
    private String[] attributes = new String[0];
    private String text = "";

    DomEventReader(String[] fields) {
        this.fields = fields;
    }

    @Override
    public boolean hasNext() {
        return position < fields.length && !fields[position].isEmpty();
    }

    @Override
    public int next() {
        String kind = fields[position++];
        switch (kind) {
            case "S":
                prefix = fields[position++];
                localName = fields[position++];
                namespace = fields[position++];
                int count = Integer.parseInt(fields[position++]);
                attributes = new String[count * 3];
                for (int i = 0; i < attributes.length; i++) {
                    attributes[i] = fields[position++];
                }
                type = XMLStreamConstants.START_ELEMENT;
                break;
            case "C":
                text = fields[position++];
                type = XMLStreamConstants.CHARACTERS;
                break;
            case "X":
                type = XMLStreamConstants.END_ELEMENT;
                break;
            case "D":
                type = XMLStreamConstants.DTD;
                break;
            default:
                throw new IllegalStateException("Unknown XML event " + kind);
        }
        return type;
    }

    @Override
    public int getEventType() {
        return type;
    }

    @Override
    public String getPrefix() {
        return prefix.isEmpty() ? null : prefix;
    }

    @Override
    public String getLocalName() {
        return localName;
    }

    @Override
    public String getNamespaceURI() {
        return namespace.isEmpty() ? null : namespace;
    }

    @Override
    public int getAttributeCount() {
        return attributes.length / 3;
    }

    @Override
    public String getAttributeLocalName(int index) {
        return attributes[index * 3];
    }

    @Override
    public String getAttributeNamespace(int index) {
        return attributes[index * 3 + 1].isEmpty() ? null : attributes[index * 3 + 1];
    }

    @Override
    public String getAttributeValue(int index) {
        return attributes[index * 3 + 2];
    }

    @Override
    public String getText() {
        return text;
    }

    @Override
    public char[] getTextCharacters() {
        return text.toCharArray();
    }

    @Override
    public int getTextStart() {
        return 0;
    }

    @Override
    public int getTextLength() {
        return text.length();
    }

    @Override
    public void close() {
        // Nothing to free.
    }
}
