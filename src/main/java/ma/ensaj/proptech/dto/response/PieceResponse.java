package ma.ensaj.proptech.dto.response;
import ma.ensaj.proptech.entity.Document;
public record PieceResponse(Long id,String nom,long octets) {
    public static PieceResponse depuis(Document d){return new PieceResponse(d.getId(),d.getNomOriginal(),d.getTailleOctets());}
}
