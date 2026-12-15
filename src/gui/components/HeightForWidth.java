package gui.components;

/** A component whose height depends on the width it is given (wrapped text, wrapping rows). */
public interface HeightForWidth {
    int heightForWidth(int width);
}
