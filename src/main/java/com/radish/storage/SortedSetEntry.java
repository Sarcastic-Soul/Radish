package com.radish.storage;

/**
 * Represents a member in a sorted set with its associated score.
 */
public class SortedSetEntry implements Comparable<SortedSetEntry> {

    private final String member;
    private double score;

    public SortedSetEntry(String member, double score) {
        this.member = member;
        this.score = score;
    }

    public String getMember() {
        return member;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    @Override
    public int compareTo(SortedSetEntry other) {
        int cmp = Double.compare(this.score, other.score);
        if (cmp != 0) return cmp;
        return this.member.compareTo(other.member); // lexicographic tiebreak
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SortedSetEntry)) return false;
        return member.equals(((SortedSetEntry) o).member);
    }

    @Override
    public int hashCode() {
        return member.hashCode();
    }
}
