package com.distantmelody.framework.skylin.services;

import java.io.IOException;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;

public class SkylinServletInputStream extends ServletInputStream//minimal implementation. Expand later.
{

	int location;
	byte[] data;
	
	public SkylinServletInputStream(byte[] data)
	{
		this.data = data;
	}
	
	@Override
	public int read() throws IOException {
		if (location == data.length)
		{
			return -1;
		}
		location++;
		return data[location - 1] & 0xFF;//InputStream.read() is 0-255; a signed byte made 0xFF look like the end of the stream
	}
	
	public int read(byte[] b)
	{
		int canRead = data.length - location;
		if (canRead == 0)
		{
			return -1;
		}
		canRead = Math.min(canRead, b.length);
		System.arraycopy(data, location, b, 0, canRead);
		location+=canRead;
		return canRead;
	}
	
	public int read(byte[] b, int off, int len)
	{
		int canRead = data.length - location;
		if (canRead == 0)
		{
			return -1;
		}
		canRead = Math.min(Math.min(canRead, len),b.length-off);
		System.arraycopy(data, location, b, off, canRead);
		location+=canRead;
		return canRead;
	}
	
	public int available()
	{
		return data.length - location;
	}

	@Override
	public boolean isFinished()
	{
		return location == data.length;
	}

	@Override
	public boolean isReady()
	{
		return true;
	}

	@Override
	public void setReadListener(ReadListener readListener)
	{
		throw new IllegalStateException("Skylin services do not read asynchronously");
	}

}
