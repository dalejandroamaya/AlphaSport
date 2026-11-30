package alphasport.model;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.ArrayList;

/**
 * Tournament news item with its {@link Comentario} list. The organizer creates it already published; a fan
 * proposes it and it stays pending until the organizer approves it.
 */
public class Noticia implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String titulo;
    private String cuerpo;
    // Display name («Administración», «Juan»...).
    private String autor;
    // Who sent it: ORGANIZADOR or AFICIONADO.
    private Rol rolAutor;
    // «2026-11-15 18:40».
    private String fecha;
    // Photo file name ("" = no photo).
    private String imagenRuta = "";
    // false = pending moderation.
    private boolean aprobado;
    // Owning championship code (null = general, from before several championships existed).
    private String campeonato;
    private ArrayList<Comentario> comentarios = new ArrayList<>();

    public Noticia() {
    }

    /**
     * Creates a news item, approved only when the author is an organizer.
     *
     * @param id       news id, or {@code 0} until stored
     * @param titulo   title
     * @param cuerpo   body
     * @param autor    display name of the author
     * @param rolAutor role of the author
     * @param fecha    date as text
     */
    public Noticia(int id, String titulo, String cuerpo, String autor, Rol rolAutor, String fecha) {
        this.id = id;
        this.titulo = titulo;
        this.cuerpo = cuerpo;
        this.autor = autor;
        this.rolAutor = rolAutor;
        this.fecha = fecha;
        // Organizer posts go out published; fan proposals wait for approval.
        this.aprobado = rolAutor == Rol.ORGANIZADOR;
    }

    public int getId() {
        return id;
    }

    /**
     * Sets the id; the repository calls it when storing the news item.
     *
     * @param id the new id
     */
    public void setId(int id) {
        this.id = id;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getCuerpo() {
        return cuerpo;
    }

    public void setCuerpo(String cuerpo) {
        this.cuerpo = cuerpo;
    }

    public String getAutor() {
        return autor;
    }

    public Rol getRolAutor() {
        return rolAutor;
    }

    public String getFecha() {
        return fecha;
    }

    public String getImagenRuta() {
        return imagenRuta == null ? "" : imagenRuta;
    }

    public void setImagenRuta(String imagenRuta) {
        this.imagenRuta = imagenRuta == null ? "" : imagenRuta;
    }

    /**
     * Tells whether the news item has a photo.
     *
     * @return {@code true} if it has one
     */
    public boolean tieneImagen() {
        return !getImagenRuta().isEmpty();
    }

    public boolean isAprobado() {
        return aprobado;
    }

    public void setAprobado(boolean aprobado) {
        this.aprobado = aprobado;
    }

    /**
     * Returns the code of the owning championship.
     *
     * @return the code, or {@code null} for general news
     */
    public String getCampeonato() {
        return campeonato;
    }

    public void setCampeonato(String campeonato) {
        this.campeonato = campeonato;
    }

    public ArrayList<Comentario> getComentarios() {
        if (comentarios == null) {
            comentarios = new ArrayList<>();
        }
        return comentarios;
    }

    /**
     * Reads a news item from a file. Files older than account sign-up store the role under its former name
     * ({@code ADMINISTRADOR} or {@code VISITANTE}); the reader hands it over as another enum and it is converted
     * by name with {@link Rol#desdeGuardado}.
     *
     * @param entrada serialized input
     * @throws IOException            if the file cannot be read
     * @throws ClassNotFoundException if a stored class is missing
     */
    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream entrada) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField campos = entrada.readFields();
        id = campos.get("id", 0);
        titulo = (String) campos.get("titulo", null);
        cuerpo = (String) campos.get("cuerpo", null);
        autor = (String) campos.get("autor", null);
        Object rol = campos.get("rolAutor", null);
        rolAutor = rol instanceof Enum<?> e ? Rol.desdeGuardado(e.name()) : null;
        fecha = (String) campos.get("fecha", null);
        imagenRuta = (String) campos.get("imagenRuta", "");
        aprobado = campos.get("aprobado", false);
        comentarios = (ArrayList<Comentario>) campos.get("comentarios", null);
        // Older files lack it, so the news item is general.
        campeonato = (String) campos.get("campeonato", null);
    }
}
