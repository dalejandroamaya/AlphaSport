package alphasport.model;

import java.io.Serializable;

/**
 * Comment on a published {@link Noticia}. The text is stored already filtered (banned words become {@code ***}),
 * so the original is never shown.
 */
public class Comentario implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String autor;
    private String texto;
    private String fecha;

    public Comentario() {
    }

    /**
     * Creates a comment.
     *
     * @param id    comment id, or {@code 0} until stored
     * @param autor author name
     * @param texto filtered text
     * @param fecha date as text
     */
    public Comentario(int id, String autor, String texto, String fecha) {
        this.id = id;
        this.autor = autor;
        this.texto = texto;
        this.fecha = fecha;
    }

    public int getId() {
        return id;
    }

    /**
     * Sets the id; the repository calls it when storing the comment.
     *
     * @param id the new id
     */
    public void setId(int id) {
        this.id = id;
    }

    public String getAutor() {
        return autor;
    }

    public String getTexto() {
        return texto;
    }

    public String getFecha() {
        return fecha;
    }
}
