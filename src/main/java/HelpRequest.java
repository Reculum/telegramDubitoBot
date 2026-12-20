

public class HelpRequest {

	public int[] diceFrequencies;
	public int[] statement;

	public double trueProb;

	public long helperId;

	HelpRequest(){

		this.diceFrequencies = new int[6];
		this.statement = new int[2];
		trueProb = 0.0;

		this.helperId = 0L;
	}

	void setHelperId(long helperId){this.helperId = helperId;}

	void parseStringIntoRolls(String inputString) throws NumberFormatException, InvalidRollException{

		int l = inputString.length();

		for (int k = 0; k < l; k++){

			char currChar = inputString.charAt(k);
			int newRoll = Integer.parseInt( String.valueOf(currChar) );

			if ( (newRoll < 1) || (newRoll > 6)){throw new InvalidRollException("An invalid number was inputted!");}

			diceFrequencies[newRoll - 1] += 1;
		}

	}


	
	
}
