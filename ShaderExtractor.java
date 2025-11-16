import java.io.IOException;
import java.nio.*;
import java.nio.channels.*;
import java.nio.channels.FileChannel.MapMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.stream.Stream;

public class ShaderExtractor
{
	private static final Path EXE_PATH = Path.of("teardown.exe");

	// base address td is loaded to at runtime. pointers in code are offset by the base, but none of this applies to the exe file
	private static final long EXE_REL = 0x140000C00L;

	private static final int SHADER_COUNT = 0xAF3D50;

	/*
		Stock shaders are laid out in the binary as roughly
			size_t ShaderOffsets[SHADER_COUNT];
			size_t ShaderLengths[SHADER_COUNT];
			char   ShaderGlob[SHADER_GLOB_SIZE];
		where ShaderGlob is all shader source code packed into a contiguous array.
	*/
	private static final int SHADER_TEXT_OFFSET_TABLE = 0xAF4300;
	private static final int SHADER_TEXT_LENGTH_TABLE = 0xAF48A0;
	private static final int SHADER_TEXT_BASE         = 0xAF4E40;

	/*
		char *ShaderPaths[SHADER_COUNT];
	*/
	private static final int SHADER_PATH_ADDR_TABLE = 0xAF3D60;

	private static MappedByteBuffer exe;

	private static int relToReal(long rel) { return (int) (rel - EXE_REL); }

	private static int getShaderCount()
	{
		return (int) exe.getLong(SHADER_COUNT);
	}

	private static int getShaderOffset(int shader)
	{
		return (int) exe.getLong(SHADER_TEXT_OFFSET_TABLE + shader*8);
	}

	private static int getShaderLength(int shader)
	{
		return (int) exe.getLong(SHADER_TEXT_LENGTH_TABLE + shader*8);
	}

	private static String getShaderText(int shader)
	{
		final long offset = getShaderOffset(shader);
		final long length = getShaderLength(shader);

		byte dst[] = new byte[(int) length];
		exe.get(SHADER_TEXT_BASE + (int) offset, dst);

		return new String(dst, StandardCharsets.UTF_8);
	}

	private static String getShaderPath(int shader)
	{
		int base = (int) (exe.getLong(SHADER_PATH_ADDR_TABLE + shader*8) - EXE_REL);

		int length = 0;
		while (exe.get(base + length) != 0) length++;

		byte dst[] = new byte[length];
		exe.get(base, dst);

		return new String(dst, StandardCharsets.UTF_8);
	}


	public static void main(String args[])
		throws IOException
	{
		try (FileChannel fc = FileChannel.open(EXE_PATH, StandardOpenOption.READ)) {
			exe = fc.map(MapMode.READ_ONLY, 0, fc.size());
			exe.order(ByteOrder.LITTLE_ENDIAN);
		}

		for (int shader = 0; shader < getShaderCount(); shader++) {
			final int    offset = getShaderOffset(shader);
			final int    length = getShaderLength(shader);
			final String text   = getShaderText(shader);
			final String path   = getShaderPath(shader);

			final Path outdir = Path.of(path);
			Files.createDirectories(outdir.getParent());
			Files.writeString(outdir, text, StandardCharsets.UTF_8);

			System.err.printf("Extracted file %s (offset %d length %d) (%d/%d)\n", path, offset, length, shader+1, getShaderCount());
		}


	}	
}
