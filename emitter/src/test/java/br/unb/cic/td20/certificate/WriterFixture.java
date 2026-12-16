package br.unb.cic.td20.certificate;
import br.unb.cic.td20.model.*;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.compat.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import org.rocksdb.*;

/** Legacy test views; all persistence is performed by the production writer. */
public final class WriterFixture implements AutoCloseable {
    private final AsyncCertificateWriter writer;
    public WriterFixture(Path directory,long seconds) { writer=new AsyncCertificateWriter(directory,seconds); }
    private WriterFixture(AsyncCertificateWriter actual) { writer=actual; }
    public static WriterFixture wrap(AsyncCertificateWriter actual) { return new WriterFixture(actual); }
    public AsyncCertificateWriter delegate() { return writer; }
    public void flush() { writer.flush(); }
    public void close() { writer.close(); }
    public void throwIfFailed() { writer.throwIfFailed(); }
    public void enqueue(PrimitiveCyclicTargetPair p,PrimitiveCertificate c) { writer.enqueue(p,c); }
    public void enqueue(PrimitiveCyclicTargetPair p,PrimitiveCertificate c,int b) { writer.enqueue(p,c,b); }
    public void enqueue(CyclicTargetPair p,List<Cycle> moves) { writer.enqueue(LegacyPairs.fromLegacy(p),LegacyCertificates.fromLegacy(SortingCertificate.complete(moves))); }
    public void enqueueClosure(CyclicTargetPair p,List<Cycle> moves,int b) { writer.enqueue(LegacyPairs.fromLegacy(p),LegacyCertificates.fromLegacy(SortingCertificate.closure(moves)),b); }
    public void enqueueClosure(PrimitiveCyclicTargetPair p,PrimitiveCertificate c,int b) { writer.enqueue(p,c,b); }
    public void enqueueObstruction(PrimitiveCyclicTargetPair p,int b) { writer.enqueueObstruction(p,b); }
    public void enqueueObstruction(CyclicTargetPair p,int b) { writer.enqueueObstruction(LegacyPairs.fromLegacy(p),b); }
    public Optional<PrimitiveCertificate> findPrimitiveResult(PrimitiveCyclicTargetPair p,int b) { return writer.findPrimitiveResult(p,b); }
    public List<Optional<PrimitiveCertificate>> findPrimitiveResults(List<PrimitiveCyclicTargetPair> p,int b) { return writer.findPrimitiveResults(p,b); }
    public Optional<SortingCertificate> findResult(CyclicTargetPair p,int b) { return writer.findPrimitiveResult(LegacyPairs.fromLegacy(p),b).map(LegacyCertificates::toLegacy); }
    public Optional<List<Cycle>> find(CyclicTargetPair p,int b) { return findResult(p,b).map(SortingCertificate::moves); }
    public List<Optional<SortingCertificate>> findResults(List<CyclicTargetPair> p,int b) { return writer.findPrimitiveResults(p.stream().map(LegacyPairs::fromLegacy).toList(),b).stream().map(r->r.map(LegacyCertificates::toLegacy)).toList(); }
    private Object field(String name) {
        try { var f=AsyncCertificateWriter.class.getDeclaredField(name);f.setAccessible(true);return f.get(writer); }
        catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    public void forEachObstruction(Consumer<byte[]> out) {
        flush();
        var db=(RocksDB)field("database");var cf=(ColumnFamilyHandle)field("obstructions");
        try(var it=db.newIterator(cf)) { for(it.seekToFirst();it.isValid();it.next()) out.accept(it.key());it.status(); }
        catch(RocksDBException e) { throw new AssertionError(e); }
    }
}
