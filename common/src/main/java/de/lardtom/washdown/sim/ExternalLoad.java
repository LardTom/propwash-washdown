package de.lardtom.washdown.sim;

@FunctionalInterface
public interface ExternalLoad {
    void apply(CopterSim sim, double h, Wrench out);
}
