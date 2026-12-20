

import java.util.LinkedList;
import java.util.Map;
import java.util.NoSuchElementException;

public class HelperQueue<T> extends LinkedList<T>{

	private Map<T, Boolean> activeUsers;

	public HelperQueue( Map<T, Boolean> activeUsers ){this.activeUsers = activeUsers;}

	@Override
	public T removeFirst() throws NoSuchElementException{

    	while (!super.isEmpty()) {

        	T firstElement = super.getFirst();

        	if ( activeUsers.get(firstElement) ) {
            	return super.removeFirst();
        	}

        	super.removeFirst();
    	}

    	throw new NoSuchElementException();
	}	

	
}
