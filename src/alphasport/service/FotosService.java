package alphasport.service;

import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioFotos;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/**
 * Player photos and team crests, stored through a {@link RepositorioFotos}. Every image is normalized before it
 * is stored so it looks consistent on any screen:
 * <ul>
 * <li><b>Player, ID style</b>: portrait 3:4, cropped at the centre (slightly towards the top, where the face
 * usually is) and reduced to 240 x 320 px as JPG.</li>
 * <li><b>Crest</b>: fitted whole, without cropping, into a transparent 256 x 256 px square as PNG.</li>
 * </ul>
 * The screens send the image as a data URL, like news photos. JPG, PNG or GIF up to 5 MB and 40 megapixels are
 * accepted, and phone photos are straightened according to their EXIF orientation.
 */
public class FotosService {

    /** Width of an ID-style player photo in pixels. */
    public static final int ANCHO_CEDULA = 240;
    /** Height of an ID-style player photo in pixels. */
    public static final int ALTO_CEDULA = 320;
    /** Side of a crest in pixels. */
    public static final int LADO_ESCUDO = 256;
    /** Largest image that is opened, so a huge image cannot exhaust memory. */
    public static final long MAXIMO_PIXELES = 40_000_000L;
    // Valid stored names; anything else, including paths, is rejected.
    private static final String PATRON_NOMBRE = "(jugador|escudo)-[a-z0-9]{12}\\.(jpg|png)";

    private final RepositorioFotos repositorio;

    /**
     * Creates the service on a photo store.
     *
     * @param repositorio where photos are stored
     */
    public FotosService(RepositorioFotos repositorio) {
        this.repositorio = repositorio;
    }

    /**
     * Tells whether a value is a new photo sent by a screen rather than the name of a stored one.
     *
     * @param valor value sent by the screen
     * @return {@code true} for a data URL
     */
    public static boolean esNueva(String valor) {
        return valor != null && valor.startsWith("data:");
    }

    /**
     * Tells whether a value is the name of a stored photo.
     *
     * @param nombre value to check
     * @return {@code true} if it matches the generated name pattern
     */
    public static boolean esNombreValido(String nombre) {
        return nombre != null && nombre.matches(PATRON_NOMBRE);
    }

    /**
     * Crops a player photo to the ID format and stores it.
     *
     * @param dataUrl photo as a data URL
     * @return the stored name
     * @throws ReglaNegocioException if the image is missing, invalid, too large or cannot be processed
     * @throws PersistenciaException if the store rejects it
     */
    public String guardarJugador(String dataUrl) throws PersistenciaException {
        return repositorio.guardar(tipoCedula(leer(dataUrl)), "jugador", "jpg");
    }

    /**
     * Fits a crest into its square and stores it.
     *
     * @param dataUrl crest as a data URL
     * @return the stored name
     * @throws ReglaNegocioException if the image is missing, invalid, too large or cannot be processed
     * @throws PersistenciaException if the store rejects it
     */
    public String guardarEscudo(String dataUrl) throws PersistenciaException {
        return repositorio.guardar(escudo(leer(dataUrl)), "escudo", "png");
    }

    /**
     * Resolves the photo value sent by a screen: a new data URL is stored, the name of a stored photo is kept,
     * and anything else means no photo.
     *
     * @param valor    value sent by the screen
     * @param esEscudo whether it is a crest rather than a player photo
     * @return the stored name, or {@code ""} for no photo
     * @throws ReglaNegocioException if a new image is invalid
     * @throws PersistenciaException if the store rejects it
     */
    public String resolver(String valor, boolean esEscudo) throws PersistenciaException {
        if (esNueva(valor)) {
            return esEscudo ? guardarEscudo(valor) : guardarJugador(valor);
        }
        return esNombreValido(valor) ? valor : "";
    }

    /**
     * Reads a stored photo.
     *
     * @param nombre stored name
     * @return the bytes, or {@code null} if the name is invalid or the photo does not exist
     * @throws PersistenciaException if the store cannot be read
     */
    public byte[] leerGuardada(String nombre) throws PersistenciaException {
        return esNombreValido(nombre) ? repositorio.leer(nombre) : null;
    }

    /**
     * Decodes a data URL into an image straightened by its EXIF orientation.
     *
     * @param dataUrl image as a data URL
     * @return the image
     * @throws ReglaNegocioException if the image is missing, WEBP, damaged, empty or larger than {@link #MAXIMO_PIXELES}
     */
    static BufferedImage leer(String dataUrl) {
        NoticiasService.Imagen imagen = NoticiasService.imagenDesdeDataUrl(dataUrl);
        if (imagen == null) {
            throw new ReglaNegocioException("No se recibió ninguna foto.");
        }
        if (imagen.extension().equals("webp")) {
            throw new ReglaNegocioException("Las fotos WEBP no se pueden recortar: use una JPG o PNG.");
        }
        BufferedImage img;
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(imagen.datos()))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw new ReglaNegocioException("No se pudo abrir la foto: use una imagen JPG o PNG.");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(entrada, true, true);
                long pixeles = (long) lector.getWidth(0) * lector.getHeight(0);
                if (pixeles > MAXIMO_PIXELES) {
                    throw new ReglaNegocioException("La foto es demasiado grande (máximo 40 megapíxeles).");
                }
                img = lector.read(0);
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ReglaNegocioException r) {
                throw r;
            }
            throw new ReglaNegocioException("La foto está dañada o no se puede abrir.");
        }
        if (img == null || img.getWidth() < 1 || img.getHeight() < 1) {
            throw new ReglaNegocioException("La foto está vacía.");
        }
        return enderezar(img, orientacionExif(imagen.datos()));
    }

    /**
     * Crops an image to portrait 3:4 at the centre, slightly towards the top, and reduces it to 240 x 320 JPG.
     *
     * @param img source image
     * @return the JPG bytes
     * @throws ReglaNegocioException if the image cannot be encoded
     */
    static byte[] tipoCedula(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        double proporcion = (double) ANCHO_CEDULA / ALTO_CEDULA;
        int cx, cy, cw, ch;
        // Wider than an ID photo: crop the sides; taller: crop the bottom and a little of the top.
        if ((double) w / h > proporcion) {
            ch = h;
            cw = Math.max(1, (int) Math.round(h * proporcion));
            cx = (w - cw) / 2;
            cy = 0;
        } else {
            cw = w;
            ch = Math.max(1, (int) Math.round(w / proporcion));
            cx = 0;
            cy = (int) Math.round((h - ch) * 0.3);
        }
        BufferedImage recorte = img.getSubimage(cx, cy, Math.min(cw, w - cx), Math.min(ch, h - cy));
        BufferedImage destino = new BufferedImage(ANCHO_CEDULA, ALTO_CEDULA, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = destino.createGraphics();
        // Transparent PNGs end up on a white background, like an ID photo.
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, ANCHO_CEDULA, ALTO_CEDULA);
        dibujar(g, reducir(recorte, ANCHO_CEDULA, ALTO_CEDULA), 0, 0, ANCHO_CEDULA, ALTO_CEDULA);
        g.dispose();
        return jpg(destino, 0.88f);
    }

    /**
     * Fits a whole crest, centred, into a transparent 256 x 256 PNG.
     *
     * @param img source image
     * @return the PNG bytes
     * @throws ReglaNegocioException if the image cannot be encoded
     */
    static byte[] escudo(BufferedImage img) {
        int margen = 8, caja = LADO_ESCUDO - 2 * margen;
        double escala = Math.min((double) caja / img.getWidth(), (double) caja / img.getHeight());
        int w = Math.max(1, (int) Math.round(img.getWidth() * escala));
        int h = Math.max(1, (int) Math.round(img.getHeight() * escala));
        BufferedImage destino = new BufferedImage(LADO_ESCUDO, LADO_ESCUDO, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = destino.createGraphics();
        dibujar(g, reducir(img, w, h), (LADO_ESCUDO - w) / 2, (LADO_ESCUDO - h) / 2, w, h);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            ImageIO.write(destino, "png", salida);
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo procesar el escudo.");
        }
        return salida.toByteArray();
    }

    /** Halves the image repeatedly before the last step, which is sharper than one large reduction. */
    private static BufferedImage reducir(BufferedImage img, int w, int h) {
        BufferedImage actual = aArgb(img);
        while (actual.getWidth() / 2 >= w && actual.getHeight() / 2 >= h) {
            BufferedImage mitad = new BufferedImage(actual.getWidth() / 2, actual.getHeight() / 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = mitad.createGraphics();
            dibujar(g, actual, 0, 0, mitad.getWidth(), mitad.getHeight());
            g.dispose();
            actual = mitad;
        }
        return actual;
    }

    private static BufferedImage aArgb(BufferedImage img) {
        if (img.getType() == BufferedImage.TYPE_INT_ARGB) {
            return img;
        }
        BufferedImage copia = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copia.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return copia;
    }

    private static void dibujar(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(img, x, y, w, h, null);
    }

    private static byte[] jpg(BufferedImage img, float calidad) {
        ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream salida = ImageIO.createImageOutputStream(bytes)) {
            escritor.setOutput(salida);
            ImageWriteParam p = escritor.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(calidad);
            escritor.write(null, new IIOImage(img, null, null), p);
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo procesar la foto.");
        } finally {
            escritor.dispose();
        }
        return bytes.toByteArray();
    }

    /**
     * Rotates the image according to the EXIF orientation tag (3 = 180°, 6 = 90° clockwise, 8 = 90° anticlockwise).
     *
     * @param img         image as decoded
     * @param orientacion EXIF orientation value
     * @return the straightened image, or the same image when no rotation applies
     */
    static BufferedImage enderezar(BufferedImage img, int orientacion) {
        int grados = switch (orientacion) {
            case 3, 4 -> 180;
            case 5, 6 -> 90;
            case 7, 8 -> 270;
            default -> 0;
        };
        if (grados == 0) {
            return img;
        }
        int w = img.getWidth(), h = img.getHeight();
        boolean gira = grados != 180;
        BufferedImage destino = new BufferedImage(gira ? h : w, gira ? w : h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = destino.createGraphics();
        g.translate(destino.getWidth() / 2.0, destino.getHeight() / 2.0);
        g.rotate(Math.toRadians(grados));
        g.drawImage(img, -w / 2, -h / 2, null);
        g.dispose();
        return destino;
    }

    /**
     * Reads the EXIF {@code Orientation} tag of a JPG.
     *
     * @param d image bytes
     * @return the orientation value, or {@code 1} if there is none or it cannot be read
     */
    static int orientacionExif(byte[] d) {
        try {
            if (d.length < 4 || (d[0] & 0xFF) != 0xFF || (d[1] & 0xFF) != 0xD8) {
                return 1;
            }
            int i = 2;
            while (i + 4 < d.length && (d[i] & 0xFF) == 0xFF) {
                int marca = d[i + 1] & 0xFF;
                int largo = ((d[i + 2] & 0xFF) << 8) | (d[i + 3] & 0xFF);
                if (marca == 0xE1 && i + 10 < d.length && d[i + 4] == 'E' && d[i + 5] == 'x' && d[i + 6] == 'i' && d[i + 7] == 'f') {
                    int tiff = i + 10;
                    boolean intel = d[tiff] == 'I';
                    int ifd = tiff + leerEntero(d, tiff + 4, 4, intel);
                    int entradas = leerEntero(d, ifd, 2, intel);
                    for (int k = 0; k < entradas; k++) {
                        int e = ifd + 2 + k * 12;
                        if (leerEntero(d, e, 2, intel) == 0x0112) {
                            return leerEntero(d, e + 8, 2, intel);
                        }
                    }
                    return 1;
                }
                if (marca == 0xDA) {
                    // Image data starts here, so there is no EXIF segment.
                    return 1;
                }
                i += 2 + largo;
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            // Truncated EXIF: the photo is used as it comes.
        }
        return 1;
    }

    private static int leerEntero(byte[] d, int pos, int bytes, boolean intel) {
        int v = 0;
        for (int k = 0; k < bytes; k++) {
            int b = d[pos + k] & 0xFF;
            v = intel ? v | (b << (8 * k)) : (v << 8) | b;
        }
        return v;
    }
}
