package giaction.element;

import giaction.party.PartyCharacter;

public enum Element {
    PYRO, HYDRO, CRYO, ELECTRO, DENDRO, ANEMO, GEO, NEUTRAL;

    public static Element of(PartyCharacter c) {
        return c == PartyCharacter.TRAVELER_LIGHT ? NEUTRAL : valueOf(c.name());
    }

    public int color() {
        return this == NEUTRAL ? 0xFFFFFFFF : PartyCharacter.valueOf(name()).color();
    }

    public static int capacity(PartyCharacter c) { return of(c).wave() ? 10 : 100; }

    public boolean wave() { return this != NEUTRAL; }
}
