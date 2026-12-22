package it.pccalcio.manager.engine;

import java.util.Arrays;

public final class Player {
    public int id;
    public String fullName;
    public String surname;
    public int role;
    public int nationality;
    public int ownerTeamId;
    public int basePosition;
    public int position;
    public int availability;
    public int unavailableFromRound;
    public int unavailableDuration;
    public int disciplinePoints;
    public double value;
    public final int[] attributes;

    public Player(
            int id,
            String fullName,
            String surname,
            int role,
            int nationality,
            int ownerTeamId,
            int basePosition,
            int position,
            int availability,
            int unavailableFromRound,
            int unavailableDuration,
            int disciplinePoints,
            double value,
            int[] attributes
    ) {
        this.id = id;
        this.fullName = fullName;
        this.surname = surname;
        this.role = role;
        this.nationality = nationality;
        this.ownerTeamId = ownerTeamId;
        this.basePosition = basePosition;
        this.position = position;
        this.availability = availability;
        this.unavailableFromRound = unavailableFromRound;
        this.unavailableDuration = unavailableDuration;
        this.disciplinePoints = disciplinePoints;
        this.value = value;
        this.attributes = Arrays.copyOf(attributes, attributes.length);
    }

    public int averageRating() {
        int total = 0;
        for (int index = 0; index < Math.min(4, attributes.length); index++) {
            total += attributes[index];
        }
        return total / 4;
    }

    public Player copy() {
        return new Player(
                id,
                fullName,
                surname,
                role,
                nationality,
                ownerTeamId,
                basePosition,
                position,
                availability,
                unavailableFromRound,
                unavailableDuration,
                disciplinePoints,
                value,
                attributes
        );
    }
}
